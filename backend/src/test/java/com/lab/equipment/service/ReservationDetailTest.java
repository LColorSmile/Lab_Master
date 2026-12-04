package com.lab.equipment.service;

import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.entity.Reservation;
import com.lab.equipment.mapper.*;
import com.lab.equipment.service.impl.ReservationServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationDetailTest {
    @Mock ReservationMapper reservationMapper;
    @Mock SysUserMapper userMapper;
    @Mock EquipmentMapper equipmentMapper;
    @Mock BlacklistRulesMapper blacklistRulesMapper;
    @InjectMocks ReservationServiceImpl service;

    @BeforeEach void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))));
    }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    private Reservation reservation(String status, String fulfillment, int minutes) {
        Reservation r = new Reservation();
        r.setId(7L); r.setUserId(1L); r.setEquipmentId(9L);
        r.setStatus(status); r.setFulfillStatus(fulfillment);
        r.setStartTime(LocalDateTime.now().plusMinutes(minutes));
        r.setEndTime(r.getStartTime().plusHours(1));
        when(reservationMapper.selectById(7L)).thenReturn(r);
        return r;
    }
    @Test void approvedInWindowCanCheckIn() {
        reservation("APPROVED", "NOT_STARTED", 5);
        Reservation r=service.getDetail(7L);
        assertTrue(r.getCanCheckIn()); assertFalse(r.getCanCheckOut()); assertNull(r.getCheckInHint());
    }
    @Test void futureBookingShowsEntryWithTimeHint() {
        reservation("APPROVED", "NOT_STARTED", 60);
        Reservation r=service.getDetail(7L);
        assertTrue(r.getCanCheckIn()); assertNotNull(r.getCheckInHint());
    }
    @Test void checkedInBookingCanCheckOut() {
        reservation("APPROVED", "CHECKED_IN", -10);
        Reservation r=service.getDetail(7L);
        assertFalse(r.getCanCheckIn()); assertTrue(r.getCanCheckOut()); assertNull(r.getCheckOutHint());
    }
    @Test void pendingBookingHasNoFulfillmentActions() {
        reservation("PENDING", "NOT_STARTED", 5);
        Reservation r=service.getDetail(7L);
        assertFalse(r.getCanCheckIn()); assertFalse(r.getCanCheckOut());
    }
    @Test void completedBookingHasNoFulfillmentActions() {
        reservation("APPROVED", "COMPLETED", -10);
        Reservation r=service.getDetail(7L);
        assertFalse(r.getCanCheckIn()); assertFalse(r.getCanCheckOut());
    }
    @Test void anotherUsersDetailsRemainForbidden() {
        reservation("APPROVED", "NOT_STARTED", 5).setUserId(2L);
        assertThrows(BusinessException.class, () -> service.getDetail(7L));
        verifyNoInteractions(blacklistRulesMapper);
    }
}
