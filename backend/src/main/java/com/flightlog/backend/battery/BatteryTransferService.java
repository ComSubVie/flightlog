package com.flightlog.backend.battery;

import com.flightlog.backend.common.web.ApiException;
import com.flightlog.backend.pilot.Pilot;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BatteryTransferService {
    public static final String FORMAT_JSON = "json";
    public static final String FORMAT_SQLITE = "sqlite";
    public static final String FORMAT_CSV = "csv";
    public static final String FORMAT_XLSX = "xlsx";
    public static final long MAX_FILE_BYTES = 64L * 1024 * 1024;
    public static final long MAX_EXPANDED_BYTES = 128L * 1024 * 1024;
    public static final long MAX_ZIP_ENTRIES = 256;
    public static final long MAX_WORKSHEET_ROWS = 1_048_576L;
    public static final Limits PRODUCTION = new Limits(
            MAX_FILE_BYTES, MAX_EXPANDED_BYTES, MAX_ZIP_ENTRIES, MAX_WORKSHEET_ROWS);
    private static final int PAGE_SIZE = 100;
    private static final String JSON_MEDIA_TYPE = "application/json";
    private static final String SQLITE_MEDIA_TYPE = "application/vnd.sqlite3";
    private static final String CSV_MEDIA_TYPE = "text/csv; charset=UTF-8";
    private static final String XLSX_MEDIA_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private final BatteryRepository batteryRepository;
    private final ChargeRepository chargeRepository;
    private final Limits limits;
    private final BatteryTransferJsonWriter jsonWriter = new BatteryTransferJsonWriter();
    private final BatteryTransferSqliteWriter sqliteWriter = new BatteryTransferSqliteWriter();
    private final BatteryTransferTabularWriter tabularWriter = new BatteryTransferTabularWriter();

    @Autowired
    public BatteryTransferService(BatteryRepository batteryRepository, ChargeRepository chargeRepository) {
        this(batteryRepository, chargeRepository, PRODUCTION);
    }

    public BatteryTransferService(BatteryRepository batteryRepository, ChargeRepository chargeRepository,
            Limits limits) {
        this.batteryRepository = batteryRepository;
        this.chargeRepository = chargeRepository;
        this.limits = limits;
    }

    public record Limits(long fileBytes, long expandedBytes, long zipEntries, long worksheetRows) {
        public Limits {
            if (fileBytes < 0 || expandedBytes < 0 || zipEntries < 0 || worksheetRows < 0) {
                throw new IllegalArgumentException("Battery export limits must not be negative");
            }
        }
    }

    public record Download(byte[] content, String mediaType, String filename) {
    }

    static boolean supportsFormat(String format) {
        return FORMAT_JSON.equals(format) || FORMAT_SQLITE.equals(format)
                || FORMAT_CSV.equals(format) || FORMAT_XLSX.equals(format);
    }

    static String mediaType(String format) {
        return switch (format) {
            case FORMAT_JSON -> JSON_MEDIA_TYPE;
            case FORMAT_SQLITE -> SQLITE_MEDIA_TYPE;
            case FORMAT_CSV -> CSV_MEDIA_TYPE;
            case FORMAT_XLSX -> XLSX_MEDIA_TYPE;
            default -> throw ApiException.badRequest("format must be json, sqlite, csv, or xlsx");
        };
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Download export(String format, boolean bom) {
        if (!supportsFormat(format)) {
            throw ApiException.badRequest("format must be json, sqlite, csv, or xlsx");
        }
        if (bom && !FORMAT_CSV.equals(format)) {
            throw ApiException.badRequest("bom is supported only for csv");
        }
        BatteryTransferDocument document = loadDocument();
        byte[] content = switch (format) {
            case FORMAT_JSON -> jsonWriter.write(document, limits.fileBytes());
            case FORMAT_SQLITE -> sqliteWriter.write(document, limits.fileBytes());
            case FORMAT_CSV -> tabularWriter.csv(document, bom, limits);
            default -> tabularWriter.xlsx(document, limits);
        };
        return new Download(content, mediaType(format), "battery-data." + format);
    }

    private BatteryTransferDocument loadDocument() {
        List<Battery> batteries = loadAllBatteries();
        Map<Long, String> batteryKeys = new HashMap<>();
        for (Battery battery : batteries) {
            batteryKeys.put(battery.getId(), battery.getTransferKey());
        }
        List<BatteryTransferDocument.BatteryRecord> batteryRecords = batteries.stream()
                .map(this::toBatteryRecord)
                .sorted(Comparator.comparing(BatteryTransferDocument.BatteryRecord::key))
                .toList();
        List<Charge> charges = loadAllCharges();
        List<Long> chargeIds = charges.stream().map(Charge::getId).toList();
        Map<Long, List<BigDecimal>> voltages = loadVoltages(chargeIds);
        Map<Long, List<BigDecimal>> resistances = loadResistances(chargeIds);
        List<BatteryTransferDocument.ChargeRecord> chargeRecords = charges.stream()
                .map(charge -> new BatteryTransferDocument.ChargeRecord(
                        charge.getTransferKey(), batteryKeys.get(charge.getBatteryId()),
                        charge.getChargedAt(), charge.getCapacityCharged(),
                        voltages.get(charge.getId()), resistances.get(charge.getId())))
                .sorted(Comparator.comparing(BatteryTransferDocument.ChargeRecord::key))
                .toList();
        return new BatteryTransferDocument(BatteryTransferDocument.FORMAT_VERSION, batteryRecords, chargeRecords);
    }

    private List<Battery> loadAllBatteries() {
        List<Battery> batteries = new ArrayList<>();
        int pageNumber = 0;
        Page<Battery> page;
        do {
            page = batteryRepository.findAll(PageRequest.of(pageNumber++, PAGE_SIZE,
                    Sort.by(Sort.Direction.ASC, "id")));
            batteries.addAll(page.getContent());
        } while (page.hasNext());
        return batteries;
    }

    private List<Charge> loadAllCharges() {
        List<Charge> charges = new ArrayList<>();
        int pageNumber = 0;
        Page<Charge> page;
        do {
            page = chargeRepository.findAll(PageRequest.of(pageNumber++, PAGE_SIZE,
                    Sort.by(Sort.Direction.ASC, "id")));
            charges.addAll(page.getContent());
        } while (page.hasNext());
        return charges;
    }

    private Map<Long, List<BigDecimal>> loadVoltages(List<Long> chargeIds) {
        Map<Long, List<BigDecimal>> voltages = new HashMap<>();
        for (int start = 0; start < chargeIds.size(); start += PAGE_SIZE) {
            List<Long> batch = chargeIds.subList(start, Math.min(start + PAGE_SIZE, chargeIds.size()));
            for (Charge charge : chargeRepository.findWithVoltagesByIdIn(batch)) {
                voltages.put(charge.getId(), charge.getCellVoltages());
            }
        }
        return voltages;
    }

    private Map<Long, List<BigDecimal>> loadResistances(List<Long> chargeIds) {
        Map<Long, List<BigDecimal>> resistances = new HashMap<>();
        for (int start = 0; start < chargeIds.size(); start += PAGE_SIZE) {
            List<Long> batch = chargeIds.subList(start, Math.min(start + PAGE_SIZE, chargeIds.size()));
            for (Charge charge : chargeRepository.findWithResistancesByIdIn(batch)) {
                resistances.put(charge.getId(), charge.getCellResistances());
            }
        }
        return resistances;
    }

    private BatteryTransferDocument.BatteryRecord toBatteryRecord(Battery battery) {
        List<String> pilotKeys = battery.getPilots().stream()
                .map(Pilot::getTransferKey)
                .sorted()
                .toList();
        return new BatteryTransferDocument.BatteryRecord(
                battery.getTransferKey(), pilotKeys, battery.getName(), battery.getCellCount(),
                battery.getCapacity(), battery.getCRating(), battery.getChargeCRating(),
                battery.getMaxDischargeCRating(), battery.getManufacturer(), battery.getBatteryType(),
                battery.getWeightGrams(), battery.getCycles(), battery.getPurchaseDate(),
                battery.getStatus() == null ? null : battery.getStatus().name());
    }
}
