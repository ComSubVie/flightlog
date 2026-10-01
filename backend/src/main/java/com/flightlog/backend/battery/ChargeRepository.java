package com.flightlog.backend.battery;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChargeRepository extends JpaRepository<Charge, Long> {
    Page<Charge> findByBatteryId(Long batteryId, Pageable pageable);
}