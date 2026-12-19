package com.appointment.booking.repository;

import com.appointment.booking.entity.ServiceItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ServiceItemRepository extends JpaRepository<ServiceItem, Long>, JpaSpecificationExecutor<ServiceItem> {

    List<ServiceItem> findByActiveTrueOrderByCategoryAscNameAsc();

    @Query("select distinct s.category from ServiceItem s where s.active = true order by s.category")
    List<String> findActiveCategories();
}
