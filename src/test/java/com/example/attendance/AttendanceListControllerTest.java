package com.example.attendance;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AttendanceListControllerTest {

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private AttendanceRepository attendanceRepository;

    @InjectMocks
    private AttendanceListController controller;

    @Test
    void UT026_未ログイン時はログイン画面へリダイレクト() {
        MockHttpSession session = new MockHttpSession();
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller.showList(model, session);

        assertEquals("redirect:/login", view);
        verifyNoInteractions(employeeRepository, attendanceRepository);
    }

    @Test
    void UT027_ログイン中社員が存在しない場合はセッション破棄してログイン画面へ() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 99L);
        when(employeeRepository.findById(99L)).thenReturn(Optional.empty());

        ExtendedModelMap model = new ExtendedModelMap();
        String view = controller.showList(model, session);

        assertEquals("redirect:/login", view);
        assertTrue(session.isInvalid());
    }

    @Test
    @SuppressWarnings("unchecked")
    void UT028_一覧正常表示と各ステータス件数カウントおよび備考表示() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);

        Employee e1 = Employee.builder().id(1L).employeeNo("01").name("山田太郎").department("開発第1部").manager(true).note("特記").build();
        Employee e2 = Employee.builder().id(2L).employeeNo("02").name("鈴木一郎").department("開発第1部").note("午前外出").build();
        Employee e3 = Employee.builder().id(3L).employeeNo("03").name("佐藤花子").department("開発第1部").note("").build();
        Employee e4 = Employee.builder().id(4L).employeeNo("04").name("田中次郎").department("開発第1部").note(null).build();

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(e1));
        when(employeeRepository.findByDepartmentOrderByIdAsc("開発第1部")).thenReturn(List.of(e1, e2, e3, e4));

        when(attendanceRepository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class)))
                .thenReturn(Optional.of(AttendanceRecord.builder().workStatus(WorkStatus.WORKING).workLocation("オフィス").clockInTime(LocalTime.of(9, 0)).build()));
        when(attendanceRepository.findByEmployeeIdAndTargetDate(eq(2L), any(LocalDate.class)))
                .thenReturn(Optional.of(AttendanceRecord.builder().workStatus(WorkStatus.ON_BREAK).workLocation("自宅").clockInTime(LocalTime.of(9, 30)).build()));
        when(attendanceRepository.findByEmployeeIdAndTargetDate(eq(3L), any(LocalDate.class)))
                .thenReturn(Optional.of(AttendanceRecord.builder().workStatus(WorkStatus.LEFT).workLocation("オフィス").clockInTime(LocalTime.of(9, 0)).clockOutTime(LocalTime.of(18, 0)).build()));
        when(attendanceRepository.findByEmployeeIdAndTargetDate(eq(4L), any(LocalDate.class)))
                .thenReturn(Optional.of(AttendanceRecord.builder().workStatus(WorkStatus.BEFORE_WORK).build()));

        ExtendedModelMap model = new ExtendedModelMap();
        String view = controller.showList(model, session);

        assertEquals("attendance_list", view);
        assertEquals(4, model.getAttribute("countTotal"));
        assertEquals(2, model.getAttribute("countWorking"));
        assertEquals(1, model.getAttribute("countLeft"));
        assertEquals(1, model.getAttribute("countBefore"));

        List<AttendanceListDto> list = (List<AttendanceListDto>) model.getAttribute("attendanceList");
        assertNotNull(list);
        assertEquals("(自分)", list.get(0).getNote());
        assertEquals("午前外出", list.get(1).getNote());
        assertEquals("-", list.get(2).getNote());
        assertEquals("-", list.get(3).getNote());
    }

    @Test
    void UT029_部署未設定の社員は開発第1部として取得される() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        Employee me = Employee.builder().id(1L).name("山田太郎").department("").build();

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(me));
        when(employeeRepository.findByDepartmentOrderByIdAsc("開発第1部")).thenReturn(List.of(me));
        when(attendanceRepository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.empty());

        ExtendedModelMap model = new ExtendedModelMap();
        String view = controller.showList(model, session);

        assertEquals("attendance_list", view);
        assertEquals("開発第1部", model.getAttribute("department"));
        verify(employeeRepository, times(1)).findByDepartmentOrderByIdAsc("開発第1部");
    }

    @Test
    @SuppressWarnings("unchecked")
    void UT030_当日勤怠レコードがない社員のデフォルト表示() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        Employee me = Employee.builder().id(1L).employeeNo("01").name("山田太郎").department("開発第1部").build();

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(me));
        when(employeeRepository.findByDepartmentOrderByIdAsc("開発第1部")).thenReturn(List.of(me));
        when(attendanceRepository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.empty());

        ExtendedModelMap model = new ExtendedModelMap();
        controller.showList(model, session);

        List<AttendanceListDto> list = (List<AttendanceListDto>) model.getAttribute("attendanceList");
        AttendanceListDto dto = list.get(0);
        assertEquals("未出勤", dto.getStatusLabel());
        assertEquals("-", dto.getWorkLocation());
        assertEquals("-", dto.getClockInTime());
        assertEquals("-", dto.getClockOutTime());
    }

    @Test
    void UT031_上司フラグによるisManager属性の設定() {
        // 上司
        MockHttpSession session1 = new MockHttpSession();
        session1.setAttribute("loginEmpId", 1L);
        Employee manager = Employee.builder().id(1L).name("上司").department("開発第1部").manager(true).build();
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(manager));
        when(employeeRepository.findByDepartmentOrderByIdAsc("開発第1部")).thenReturn(List.of(manager));
        when(attendanceRepository.findByEmployeeIdAndTargetDate(eq(1L), any(LocalDate.class))).thenReturn(Optional.empty());

        ExtendedModelMap model1 = new ExtendedModelMap();
        controller.showList(model1, session1);
        assertEquals(true, model1.getAttribute("isManager"));

        // 一般社員
        MockHttpSession session2 = new MockHttpSession();
        session2.setAttribute("loginEmpId", 2L);
        Employee staff = Employee.builder().id(2L).name("一般").department("開発第1部").manager(false).build();
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(staff));
        when(employeeRepository.findByDepartmentOrderByIdAsc("開発第1部")).thenReturn(List.of(staff));
        when(attendanceRepository.findByEmployeeIdAndTargetDate(eq(2L), any(LocalDate.class))).thenReturn(Optional.empty());

        ExtendedModelMap model2 = new ExtendedModelMap();
        controller.showList(model2, session2);
        assertEquals(false, model2.getAttribute("isManager"));
    }

    @Test
    void UT032_連絡先の正常更新() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        Employee emp = Employee.builder().id(1L).name("山田太郎").build();
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(emp));

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        String view = controller.updateContact("090-9999-9999", "new@example.com", "直帰", session, redirect);

        assertEquals("redirect:/attendance/list", view);
        assertEquals("090-9999-9999", emp.getPhone());
        assertEquals("new@example.com", emp.getEmail());
        assertEquals("直帰", emp.getNote());
        assertEquals("連絡先情報を更新しました。", redirect.getFlashAttributes().get("successMessage"));
        verify(employeeRepository, times(1)).save(emp);
    }

    @Test
    void UT033_未ログイン時の連絡先更新はログイン画面へ() {
        MockHttpSession session = new MockHttpSession();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        String view = controller.updateContact("090-9999-9999", "new@example.com", "直帰", session, redirect);

        assertEquals("redirect:/login", view);
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void UT034_対象社員が存在しない場合の連絡先更新エラー() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 99L);
        when(employeeRepository.findById(99L)).thenReturn(Optional.empty());

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        String view = controller.updateContact("090-9999-9999", "new@example.com", "直帰", session, redirect);

        assertEquals("redirect:/attendance/list", view);
        assertEquals("対象の社員データが見つかりません。", redirect.getFlashAttributes().get("errorMessage"));
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void UT035_上司による社員追加成功() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        Employee manager = Employee.builder().id(1L).department("開発第1部").manager(true).build();
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(manager));
        when(employeeRepository.existsByEmployeeNo("05")).thenReturn(false);

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        String view = controller.addEmployee("05", "高橋三郎", "pass", "営業部", "090-1111-2222", "t@example.com", "中途", true, session, redirect);

        assertEquals("redirect:/attendance/list", view);
        assertEquals("社員「高橋三郎」を追加しました。", redirect.getFlashAttributes().get("successMessage"));

        ArgumentCaptor<Employee> captor = ArgumentCaptor.forClass(Employee.class);
        verify(employeeRepository, times(1)).save(captor.capture());
        Employee saved = captor.getValue();
        assertEquals("05", saved.getEmployeeNo());
        assertEquals("高橋三郎", saved.getName());
        assertEquals("pass", saved.getPassword());
        assertEquals("営業部", saved.getDepartment());
        assertEquals("090-1111-2222", saved.getPhone());
        assertEquals("t@example.com", saved.getEmail());
        assertEquals("中途", saved.getNote());
        assertTrue(saved.isManagerAccount());
    }

    @Test
    void UT036_社員追加時のトリムと初期パスワードおよびデフォルト部署補完() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        Employee manager = Employee.builder().id(1L).department("開発第1部").manager(true).build();
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(manager));
        when(employeeRepository.existsByEmployeeNo("05")).thenReturn(false);

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        controller.addEmployee(" 05 ", " 高橋三郎 ", "", "", null, null, null, false, session, redirect);

        ArgumentCaptor<Employee> captor = ArgumentCaptor.forClass(Employee.class);
        verify(employeeRepository, times(1)).save(captor.capture());
        Employee saved = captor.getValue();
        assertEquals("05", saved.getEmployeeNo());
        assertEquals("高橋三郎", saved.getName());
        assertEquals("1234", saved.getPassword());
        assertEquals("開発第1部", saved.getDepartment());
        assertFalse(saved.isManagerAccount());
    }

    @Test
    void UT037_未ログイン時の社員追加はログイン画面へ() {
        MockHttpSession session = new MockHttpSession();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        String view = controller.addEmployee("05", "高橋三郎", null, null, null, null, null, false, session, redirect);

        assertEquals("redirect:/login", view);
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void UT038_一般社員による社員追加は権限エラー() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 2L);
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(Employee.builder().id(2L).manager(false).build()));

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        String view = controller.addEmployee("05", "高橋三郎", null, null, null, null, null, false, session, redirect);

        assertEquals("redirect:/attendance/list", view);
        assertEquals("社員の追加は上司アカウントのみ行えます。", redirect.getFlashAttributes().get("errorMessage"));
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void UT039_社員追加で社員番号が空なら必須エラー() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(Employee.builder().id(1L).manager(true).build()));

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        controller.addEmployee("  ", "高橋三郎", null, null, null, null, null, false, session, redirect);

        assertEquals("社員番号と氏名は必須です。", redirect.getFlashAttributes().get("errorMessage"));
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void UT040_社員追加で氏名が空なら必須エラー() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(Employee.builder().id(1L).manager(true).build()));

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        controller.addEmployee("05", "", null, null, null, null, null, false, session, redirect);

        assertEquals("社員番号と氏名は必須です。", redirect.getFlashAttributes().get("errorMessage"));
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void UT041_社員番号重複でエラー() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(Employee.builder().id(1L).manager(true).build()));
        when(employeeRepository.existsByEmployeeNo("01")).thenReturn(true);

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        controller.addEmployee("01", "別名", null, null, null, null, null, false, session, redirect);

        assertEquals("社員番号「01」は既に登録されています。", redirect.getFlashAttributes().get("errorMessage"));
        verify(employeeRepository, never()).save(any());
    }

    @Test
    void UT042_上司による社員削除成功と削除順序の確認() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        Employee manager = Employee.builder().id(1L).manager(true).build();
        Employee target = Employee.builder().id(2L).name("鈴木一郎").build();

        when(employeeRepository.findById(1L)).thenReturn(Optional.of(manager));
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(target));

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        String view = controller.deleteEmployee(2L, session, redirect);

        assertEquals("redirect:/attendance/list", view);
        assertEquals("社員「鈴木一郎」を削除しました。", redirect.getFlashAttributes().get("successMessage"));

        InOrder inOrder = inOrder(attendanceRepository, employeeRepository);
        inOrder.verify(attendanceRepository, times(1)).deleteByEmployeeId(2L);
        inOrder.verify(employeeRepository, times(1)).delete(target);
    }

    @Test
    void UT043_未ログイン時の社員削除はログイン画面へ() {
        MockHttpSession session = new MockHttpSession();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

        String view = controller.deleteEmployee(2L, session, redirect);

        assertEquals("redirect:/login", view);
        verifyNoInteractions(attendanceRepository);
        verify(employeeRepository, never()).delete(any());
    }

    @Test
    void UT044_一般社員による社員削除は権限エラー() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 2L);
        when(employeeRepository.findById(2L)).thenReturn(Optional.of(Employee.builder().id(2L).manager(false).build()));

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        String view = controller.deleteEmployee(3L, session, redirect);

        assertEquals("redirect:/attendance/list", view);
        assertEquals("社員の削除は上司アカウントのみ行えます。", redirect.getFlashAttributes().get("errorMessage"));
        verify(attendanceRepository, never()).deleteByEmployeeId(any());
        verify(employeeRepository, never()).delete(any());
    }

    @Test
    void UT045_ログイン中の自分自身は削除できない() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(Employee.builder().id(1L).manager(true).build()));

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        String view = controller.deleteEmployee(1L, session, redirect);

        assertEquals("redirect:/attendance/list", view);
        assertEquals("ログイン中の自分自身は削除できません。", redirect.getFlashAttributes().get("errorMessage"));
        verify(attendanceRepository, never()).deleteByEmployeeId(any());
        verify(employeeRepository, never()).delete(any());
    }

    @Test
    void UT046_存在しない社員の削除は対象なしエラー() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("loginEmpId", 1L);
        when(employeeRepository.findById(1L)).thenReturn(Optional.of(Employee.builder().id(1L).manager(true).build()));
        when(employeeRepository.findById(99L)).thenReturn(Optional.empty());

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        String view = controller.deleteEmployee(99L, session, redirect);

        assertEquals("redirect:/attendance/list", view);
        assertEquals("対象の社員が見つかりません。", redirect.getFlashAttributes().get("errorMessage"));
        verify(attendanceRepository, never()).deleteByEmployeeId(any());
        verify(employeeRepository, never()).delete(any());
    }
}