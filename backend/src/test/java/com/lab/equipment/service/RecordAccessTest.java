package com.lab.equipment.service;

import com.lab.equipment.ai.AiService;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.entity.Repair;
import com.lab.equipment.entity.Reservation;
import com.lab.equipment.mapper.*;
import com.lab.equipment.service.impl.RepairServiceImpl;
import com.lab.equipment.service.impl.ReservationServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RecordAccessTest {
    @Mock ReservationMapper reservationMapper;
    @Mock RepairMapper repairMapper;
    @Mock EquipmentMapper equipmentMapper;
    @Mock SysUserMapper sysUserMapper;
    @Mock BlacklistMapper blacklistMapper;
    @Mock ReservationRulesMapper rulesMapper;
    @Mock BlacklistRulesMapper blacklistRulesMapper;
    @Mock AiService aiService;
    @InjectMocks ReservationServiceImpl reservations;
    @InjectMocks RepairServiceImpl repairs;

    @AfterEach
    void clearAuthentication() { SecurityContextHolder.clearContext(); }

    @ParameterizedTest
    @CsvSource({"STUDENT,1,true", "TEACHER,1,true", "STUDENT,2,false", "TEACHER,2,false",
                "ADMIN,2,true", "SYS_ADMIN,2,true"})
    void detailsRespectOwnershipAndRole(String role, long owner, boolean allowed) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
        assertDetailsAccess(owner, allowed);
    }

    @Test
    void missingAuthenticationDoesNotExposeDetails() {
        assertDetailsAccess(1L, false);
    }

    private void assertDetailsAccess(long owner, boolean allowed) {
        Reservation reservation = new Reservation();
        reservation.setUserId(owner);
        Repair repair = new Repair();
        repair.setReporterId(owner);
        when(reservationMapper.selectById(10L)).thenReturn(reservation);
        when(repairMapper.selectById(20L)).thenReturn(repair);
        if (allowed) {
            assertSame(reservation, reservations.getById(10L));
            assertSame(repair, repairs.getById(20L));
        } else {
            assertEquals(403, assertThrows(BusinessException.class, () -> reservations.getById(10L)).getCode());
            assertEquals(403, assertThrows(BusinessException.class, () -> repairs.getById(20L)).getCode());
            verifyNoInteractions(equipmentMapper, sysUserMapper);
        }
    }
}
