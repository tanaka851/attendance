package com.example.attendance;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EmployeeTest {

    @Test
    void UT047_managerがtrueならtrueを返す() {
        Employee emp = Employee.builder().manager(true).build();
        boolean result = emp.isManagerAccount();
        assertTrue(result);
    }

    @Test
    void UT048_managerがfalseならfalseを返す() {
        Employee emp = Employee.builder().manager(false).build();
        boolean result = emp.isManagerAccount();
        assertFalse(result);
    }

    @Test
    void UT049_managerがnullならfalseを返す() {
        Employee emp = Employee.builder().manager(null).build();
        boolean result = emp.isManagerAccount();
        assertFalse(result);
    }
}