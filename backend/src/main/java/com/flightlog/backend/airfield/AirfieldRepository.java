package com.flightlog.backend.airfield;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AirfieldRepository extends JpaRepository<Airfield, Long> {
    Page<Airfield> findByVisibility(AirfieldVisibility visibility, Pageable pageable);

    List<Airfield> findByVisibility(AirfieldVisibility visibility);

    @Query("select field from Airfield field where field.visibility = :visibility "
            + "or field.ownerPilot.id in :ownerPilotIds")
    Page<Airfield> findVisibleToOwnerProfiles(
            @Param("visibility") AirfieldVisibility visibility,
            @Param("ownerPilotIds") Collection<Long> ownerPilotIds,
            Pageable pageable);

    @Query("select distinct field from Airfield field left join field.sharedPilots shared "
            + "where field.visibility = :visibility or field.ownerPilot.id in :profileIds "
            + "or shared.id in :profileIds")
    Page<Airfield> findVisibleToProfiles(@Param("visibility") AirfieldVisibility visibility,
            @Param("profileIds") Collection<Long> profileIds, Pageable pageable);

    @Query("select distinct field from Airfield field left join field.sharedPilots shared "
            + "where field.visibility = :visibility or field.ownerPilot.id in :profileIds "
            + "or shared.id in :profileIds")
    List<Airfield> findVisibleToProfilesList(@Param("visibility") AirfieldVisibility visibility,
            @Param("profileIds") Collection<Long> profileIds);
}