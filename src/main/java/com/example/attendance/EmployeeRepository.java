package com.example.attendance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    // 部署で社員を絞り込む
    List<Employee> findByDepartmentOrderByIdAsc(String department);

    // 社員番号の重複チェック・検索用
    boolean existsByEmployeeNo(String employeeNo);
    Optional<Employee> findByEmployeeNo(String employeeNo);

    // 全社員を社員番号順で取得（勤務時間集計用）
    List<Employee> findAllByOrderByEmployeeNoAsc();
}