package com.example.attendance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface AttendanceRepository extends JpaRepository<AttendanceRecord, Long> {
    Optional<AttendanceRecord> findByEmployeeIdAndTargetDate(Long employeeId, LocalDate targetDate);
    List<AttendanceRecord> findByEmployeeIdAndTargetDateBetween(Long employeeId, LocalDate startDate, LocalDate endDate);
    void deleteByEmployeeId(Long employeeId);
}