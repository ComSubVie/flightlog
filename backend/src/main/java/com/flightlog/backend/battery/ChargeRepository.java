package com.flightlog.backend.battery;

import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChargeRepository extends JpaRepository<Charge, Long> {
    Page<Charge> findByBatteryId(Long batteryId, Pageable pageable);

    @Query("select distinct charge from Charge charge left join fetch charge.cellVoltages "
            + "where charge.id in :ids")
    List<Charge> findWithVoltagesByIdIn(@Param("ids") Collection<Long> ids);

    @Query("select distinct charge from Charge charge left join fetch charge.cellResistances "
            + "where charge.id in :ids")
    List<Charge> findWithResistancesByIdIn(@Param("ids") Collection<Long> ids);
}