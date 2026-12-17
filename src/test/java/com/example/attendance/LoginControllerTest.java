package com.example.attendance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoginControllerTest {

    @Mock
    private EmployeeRepository employeeRepository;

    @InjectMocks
    private LoginController loginController;

    @Test
    void UT001_正常ログイン() {
        Employee emp = Employee.builder().id(1L).employeeNo("01").password("1234").build();
        when(employeeRepository.findByEmployeeNo("01")).thenReturn(Optional.of(emp));

        MockHttpSession session = new MockHttpSession();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        String view = loginController.doLogin("01", "1234", session, redirect);

        assertEquals("redirect:/", view);
        assertEquals(1L, session.getAttribute("loginEmpId"));
        assertTrue(redirect.getFlashAttributes().isEmpty());
    }

    @Test
    void UT002_社員番号の前後空白がトリムされてログイン成功() {
        Employee emp = Employee.builder().id(1L).employeeNo("01").password("1234").build();
        when(employeeRepository.findByEmployeeNo("01")).thenReturn(Optional.of(emp));

        MockHttpSession session = new MockHttpSession();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        String view = loginController.doLogin(" 01 ", "1234", session, redirect);

        assertEquals("redirect:/", view);
        assertEquals(1L, session.getAttribute("loginEmpId"));
        verify(employeeRepository, times(1)).findByEmployeeNo("01");
    }

    @Test
    void UT003_社員番号未入力でエラー() {
        MockHttpSession session = new MockHttpSession();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        String view = loginController.doLogin("", "1234", session, redirect);

        assertEquals("redirect:/login", view);
        assertEquals("社員番号（ID）とパスワードを入力してください。", redirect.getFlashAttributes().get("errorMessage"));
        assertEquals("", redirect.getFlashAttributes().get("employeeNo"));
        verify(employeeRepository, never()).findByEmployeeNo(anyString());
    }

    @Test
    void UT004_パスワード未入力でエラー() {
        MockHttpSession session = new MockHttpSession();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        String view = loginController.doLogin("01", "", session, redirect);

        assertEquals("redirect:/login", view);
        assertEquals("社員番号（ID）とパスワードを入力してください。", redirect.getFlashAttributes().get("errorMessage"));
        assertEquals("01", redirect.getFlashAttributes().get("employeeNo"));
        verify(employeeRepository, never()).findByEmployeeNo(anyString());
    }

    @Test
    void UT005_存在しない社員番号でエラー() {
        when(employeeRepository.findByEmployeeNo("99")).thenReturn(Optional.empty());

        MockHttpSession session = new MockHttpSession();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        String view = loginController.doLogin("99", "1234", session, redirect);

        assertEquals("redirect:/login", view);
        assertEquals("社員番号（ID）またはパスワードが正しくありません。", redirect.getFlashAttributes().get("errorMessage"));
        assertEquals("99", redirect.getFlashAttributes().get("employeeNo"));
        assertNull(session.getAttribute("loginEmpId"));
    }

    @Test
    void UT006_パスワード不一致でエラー() {
        Employee emp = Employee.builder().id(1L).employeeNo("01").password("1234").build();
        when(employeeRepository.findByEmployeeNo("01")).thenReturn(Optional.of(emp));

        MockHttpSession session = new MockHttpSession();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        String view = loginController.doLogin("01", "wrong", session, redirect);

        assertEquals("redirect:/login", view);
        assertEquals("社員番号（ID）またはパスワードが正しくありません。", redirect.getFlashAttributes().get("errorMessage"));
        assertNull(session.getAttribute("loginEmpId"));
    }
}