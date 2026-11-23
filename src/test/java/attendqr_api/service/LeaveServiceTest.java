package attendqr_api.service;

import attendqr_api.core.Role;
import attendqr_api.entity.*;
import attendqr_api.repository.*;
import attendqr_api.security.AuthPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** Chạy LeaveService + NotificationService THẬT trên kho dữ liệu giả trong bộ nhớ. */
class LeaveServiceTest {
    static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    final LocalDate today = LocalDate.now(ZONE);

    final Fakes.Repo<LeaveRequest> reqRows = new Fakes.Repo<>();
    final Fakes.Repo<LeaveType> typeRows = new Fakes.Repo<>();
    final Fakes.Repo<Employee> empRows = new Fakes.Repo<>();
    final Fakes.Repo<EmployeeShift> asgRows = new Fakes.Repo<>();
    final Fakes.Repo<Holiday> holRows = new Fakes.Repo<>();
    final Fakes.Repo<Notification> notiRows = new Fakes.Repo<>();
    final Fakes.Repo<UserAccount> accRows = new Fakes.Repo<>();
    final LeaveService service;
    LeaveType annual, unpaid;
    Employee alice, bob;
    final AuthPrincipal aliceP, bobP, hrP, hrAliceP;

    LeaveServiceTest() {
        reqRows.query("findByEmployeeIdAndStatusInAndEndDateGreaterThanEqualAndStartDateLessThanEqual", a -> reqRows.rows.stream()
                .filter(r -> r.getEmployeeId().equals(a[0]) && ((Collection<?>) a[1]).contains(r.getStatus())
                        && !r.getEndDate().isBefore((LocalDate) a[2]) && !r.getStartDate().isAfter((LocalDate) a[3])).toList());
        reqRows.query("findByEmployeeIdAndStartDateBetween", a -> reqRows.rows.stream().filter(r -> r.getEmployeeId().equals(a[0])
                && !r.getStartDate().isBefore((LocalDate) a[1]) && !r.getStartDate().isAfter((LocalDate) a[2])).toList());
        asgRows.query("findByEmployeeIdOrderByEffectiveFromDesc", a -> asgRows.rows.stream().filter(r -> r.getEmployeeId().equals(a[0])).toList());
        holRows.query("findByHolidayDateBetweenOrderByHolidayDate", a -> holRows.rows.stream()
                .filter(h -> !h.getHolidayDate().isBefore((LocalDate) a[0]) && !h.getHolidayDate().isAfter((LocalDate) a[1])).toList());
        notiRows.query("findTop100ByRecipientAccountIdOrderByCreatedAtDesc", a -> notiRows.rows.stream().filter(n -> n.getRecipientAccountId().equals(a[0])).toList());
        accRows.query("findByEmployeeId", a -> accRows.rows.stream().filter(x -> Objects.equals(x.getEmployeeId(), a[0])).findFirst());
        accRows.query("findByRoleInAndActiveTrue", a -> accRows.rows.stream().filter(x -> ((Collection<?>) a[0]).contains(x.getRole()) && x.getActive()).toList());

        annual = leaveType("ANNUAL", true, new BigDecimal("3"));    // hạn mức nhỏ để dễ kiểm tra
        unpaid = leaveType("UNPAID", false, null);
        alice = employee("A001", "Alice"); bob = employee("B002", "Bob");
        // cả hai có ca mỗi ngày (phân ca không giới hạn) để kiểm tra không phụ thuộc thứ trong tuần
        assign(alice); assign(bob);
        UserAccount hr = account("hr1", "HR", null), aliceAcc = account("alice", "EMPLOYEE", alice.getId()), bobAcc = account("bob", "EMPLOYEE", bob.getId());
        UserAccount hrAlice = account("hralice", "HR", alice.getId());   // HR cũng là nhân viên (để thử "không tự duyệt")
        hrP = new AuthPrincipal(hr.getId(), "hr1", Role.HR, null);
        aliceP = new AuthPrincipal(aliceAcc.getId(), "alice", Role.EMPLOYEE, alice.getId());
        bobP = new AuthPrincipal(bobAcc.getId(), "bob", Role.EMPLOYEE, bob.getId());
        hrAliceP = new AuthPrincipal(hrAlice.getId(), "hralice", Role.HR, alice.getId());
        NotificationService noti = new NotificationService(Fakes.proxy(NotificationRepository.class, notiRows), Fakes.proxy(UserAccountRepository.class, accRows));
        service = new LeaveService(Fakes.proxy(LeaveRequestRepository.class, reqRows), Fakes.proxy(LeaveTypeRepository.class, typeRows),
                Fakes.proxy(EmployeeRepository.class, empRows), Fakes.proxy(EmployeeShiftRepository.class, asgRows),
                Fakes.proxy(HolidayRepository.class, holRows), noti);
    }

    LeaveType leaveType(String code, boolean paid, BigDecimal quota) {
        LeaveType t = new LeaveType(); t.setCode(code); t.setName(code); t.setPaid(paid); t.setAnnualQuotaDays(quota); t.setActive(true);
        return (LeaveType) Fakes.proxy(LeaveTypeRepository.class, typeRows).save(t);
    }
    Employee employee(String code, String name) {
        Employee e = new Employee(); e.setEmployeeCode(code); e.setFullName(name); e.setStatus("Đang làm việc");
        return (Employee) Fakes.proxy(EmployeeRepository.class, empRows).save(e);
    }
    void assign(Employee e) {
        EmployeeShift s = new EmployeeShift(); s.setEmployeeId(e.getId()); s.setShiftId(1); s.setEffectiveFrom(today.minusDays(60)); s.setEffectiveTo(null);
        Fakes.proxy(EmployeeShiftRepository.class, asgRows).save(s);
    }
    UserAccount account(String u, String role, Integer empId) {
        UserAccount a = new UserAccount(); a.setUsername(u); a.setPasswordHash("x"); a.setRole(role); a.setEmployeeId(empId); a.setActive(true); a.setCreatedAt(OffsetDateTime.now());
        return (UserAccount) Fakes.proxy(UserAccountRepository.class, accRows).save(a);
    }
    LeaveRequest submit(AuthPrincipal who, Employee e, LeaveType t, int fromOffset, int toOffset) {
        return service.submit(who, e.getId(), t.getId(), today.plusDays(fromOffset), today.plusDays(toOffset), "việc riêng");
    }
    static ResponseStatusException fails(org.junit.jupiter.api.function.Executable ex) { return assertThrows(ResponseStatusException.class, ex); }
    List<Notification> notificationsOf(AuthPrincipal p) { return notiRows.rows.stream().filter(n -> n.getRecipientAccountId().equals(p.accountId())).toList(); }

    @Test void employeeSubmitsPendingRequestWithDaysAndManagersAreNotified() {
        LeaveRequest r = submit(aliceP, alice, annual, 5, 6);
        assertEquals(LeaveRequest.PENDING, r.getStatus());
        assertEquals(new BigDecimal(2), r.getDays());
        assertEquals(1, notificationsOf(hrP).size());                   // HR nhận thông báo
        assertEquals("LEAVE_SUBMITTED", notificationsOf(hrP).get(0).getType());
        assertEquals(0, notificationsOf(aliceP).size());                // người gửi không tự nhận
    }
    @Test void holidayInsideRangeIsNotCounted() {
        Holiday h = new Holiday(); h.setHolidayDate(today.plusDays(6)); h.setName("Lễ"); h.setPaid(true);
        Fakes.proxy(HolidayRepository.class, holRows).save(h);
        assertEquals(new BigDecimal(2), submit(aliceP, alice, annual, 5, 7).getDays());   // 3 ngày - 1 ngày lễ
    }
    @Test void rangeFullOfHolidaysOrWithoutShiftIsRejected() {
        Employee noShift = employee("C003", "Chi");
        assertEquals(400, fails(() -> submit(hrP, noShift, annual, 5, 6)).getStatusCode().value());
    }
    @Test void employeeCannotRequestPastDatesButHrCan() {
        assertEquals(400, fails(() -> submit(aliceP, alice, unpaid, -3, -2)).getStatusCode().value());
        assertEquals(new BigDecimal(2), submit(hrP, alice, unpaid, -3, -2).getDays());
    }
    @Test void overlappingRequestIsRejectedButAdjacentAllowed() {
        submit(aliceP, alice, unpaid, 10, 12);
        assertEquals(409, fails(() -> submit(aliceP, alice, unpaid, 12, 14)).getStatusCode().value());
        assertEquals(409, fails(() -> submit(aliceP, alice, annual, 11, 11)).getStatusCode().value());   // khác loại vẫn trùng ngày
        assertEquals(new BigDecimal(2), submit(aliceP, alice, unpaid, 13, 14).getDays());
        submit(bobP, bob, unpaid, 10, 12);                                                               // người khác cùng ngày OK
    }
    @Test void cancelledOrRejectedRequestFreesTheDates() {
        LeaveRequest r = submit(aliceP, alice, unpaid, 10, 12);
        service.cancel(aliceP, r.getId());
        assertEquals(new BigDecimal(3), submit(aliceP, alice, unpaid, 10, 12).getDays());
    }
    @Test void quotaIsEnforcedOnSubmitIncludingPending() {
        submit(aliceP, alice, annual, 5, 6);                               // 2 ngày (hạn mức 3)
        assertEquals(400, fails(() -> submit(aliceP, alice, annual, 20, 21)).getStatusCode().value());   // +2 = 4 > 3
        assertEquals(new BigDecimal(1), submit(aliceP, alice, annual, 20, 20).getDays());                // +1 = 3 vừa đủ
    }
    @Test void quotaCannotSpanTwoYearsButUnlimitedTypeCan() {
        LocalDate dec31 = LocalDate.of(today.getYear() + 1, 12, 31);
        assertEquals(400, fails(() -> service.submit(hrP, alice.getId(), annual.getId(), dec31, dec31.plusDays(1), "x")).getStatusCode().value());
        assertEquals(new BigDecimal(2), service.submit(hrP, alice.getId(), unpaid.getId(), dec31, dec31.plusDays(1), "x").getDays());
    }
    @Test void approvalSetsDecisionAndNotifiesEmployee() {
        LeaveRequest r = submit(aliceP, alice, annual, 5, 6);
        LeaveRequest d = service.decide(hrP, r.getId(), true, "ok");
        assertEquals(LeaveRequest.APPROVED, d.getStatus());
        assertEquals("hr1", d.getDecidedBy());
        assertNotNull(d.getDecidedAt());
        assertEquals("LEAVE_APPROVED", notificationsOf(aliceP).get(0).getType());
    }
    @Test void rejectionRequiresReasonAndNotifiesWithIt() {
        LeaveRequest r = submit(aliceP, alice, annual, 5, 6);
        assertEquals(400, fails(() -> service.decide(hrP, r.getId(), false, "  ")).getStatusCode().value());
        service.decide(hrP, r.getId(), false, "Thiếu người trực");
        Notification n = notificationsOf(aliceP).get(0);
        assertEquals("LEAVE_REJECTED", n.getType());
        assertTrue(n.getBody().contains("Thiếu người trực"));
    }
    @Test void cannotDecideTwiceOrApproveOwnRequest() {
        LeaveRequest r = submit(aliceP, alice, annual, 5, 6);
        assertEquals(403, fails(() -> service.decide(hrAliceP, r.getId(), true, null)).getStatusCode().value());   // HR là chính Alice
        service.decide(hrP, r.getId(), true, null);
        assertEquals(409, fails(() -> service.decide(hrP, r.getId(), false, "x")).getStatusCode().value());
    }
    @Test void employeeCancelsOwnPendingButNotOthers() {
        LeaveRequest r = submit(aliceP, alice, unpaid, 10, 11);
        assertEquals(403, fails(() -> service.cancel(bobP, r.getId())).getStatusCode().value());
        assertEquals(LeaveRequest.CANCELLED, service.cancel(aliceP, r.getId()).getStatus());
        assertEquals(409, fails(() -> service.cancel(aliceP, r.getId())).getStatusCode().value());   // đã hủy
    }
    @Test void approvedRequestThatAlreadyStartedOnlyHrCanCancel() {
        LeaveRequest r = submit(hrP, alice, unpaid, 0, 1);       // bắt đầu hôm nay
        service.decide(hrP, r.getId(), true, null);
        assertEquals(400, fails(() -> service.cancel(aliceP, r.getId())).getStatusCode().value());
        assertEquals(LeaveRequest.CANCELLED, service.cancel(hrP, r.getId()).getStatus());
        assertEquals("LEAVE_CANCELLED", notificationsOf(aliceP).get(notificationsOf(aliceP).size() - 1).getType());
    }
    @Test void hrCreatingForEmployeeNotifiesEmployee() {
        submit(hrP, bob, unpaid, 5, 5);
        assertEquals("LEAVE_SUBMITTED", notificationsOf(bobP).get(0).getType());
    }
    @Test void inactiveEmployeeOrTypeAndBlankReasonRejected() {
        alice.setStatus("Đã nghỉ việc");
        assertEquals(400, fails(() -> submit(aliceP, alice, unpaid, 5, 5)).getStatusCode().value());
        unpaid.setActive(false);
        assertEquals(400, fails(() -> submit(bobP, bob, unpaid, 5, 5)).getStatusCode().value());
        assertEquals(400, fails(() -> service.submit(bobP, bob.getId(), annual.getId(), today.plusDays(5), today.plusDays(5), " ")).getStatusCode().value());
        assertEquals(404, fails(() -> service.submit(bobP, bob.getId(), 999, today.plusDays(5), today.plusDays(5), "x")).getStatusCode().value());
        assertEquals(404, fails(() -> service.submit(hrP, 999, annual.getId(), today.plusDays(5), today.plusDays(5), "x")).getStatusCode().value());
    }
    @Test void balanceReflectsApprovedPendingAndRemaining() {
        LeaveRequest a = submit(aliceP, alice, annual, 5, 5);   // 1 ngày
        service.decide(hrP, a.getId(), true, null);
        submit(aliceP, alice, annual, 20, 20);                  // 1 ngày chờ duyệt
        // typeRows.findByActiveTrueOrderByName cần khai báo cho balance()
        typeRows.query("findByActiveTrueOrderByName", x -> typeRows.rows.stream().filter(LeaveType::getActive).toList());
        Map<String, Object> row = service.balance(alice.getId(), today.plusDays(5).getYear()).stream().filter(m -> "ANNUAL".equals(m.get("code"))).findFirst().orElseThrow();
        assertEquals(new BigDecimal(1), row.get("approvedDays"));
        assertEquals(new BigDecimal(1), row.get("pendingDays"));
        assertEquals(new BigDecimal(1), row.get("remainingDays"));
    }
}
