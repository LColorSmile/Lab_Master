package com.lab.equipment.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.entity.Reservation;
import com.lab.equipment.entity.SysUser;
import com.lab.equipment.mapper.*;
import com.lab.equipment.service.impl.EquipmentServiceImpl;
import com.lab.equipment.service.impl.ReservationServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationPrivacyTest {
    @Mock ReservationMapper reservationMapper;
    @Mock EquipmentMapper equipmentMapper;
    @Mock SysUserMapper userMapper;
    @Mock EquipmentCategoryMapper categoryMapper;
    @Mock EquipmentUsageService usageService;
    @Mock BlacklistMapper blacklistMapper;
    @Mock ReservationRulesMapper rulesMapper;
    @Mock BlacklistRulesMapper blacklistRulesMapper;
    @InjectMocks EquipmentServiceImpl equipmentService;
    @InjectMocks ReservationServiceImpl reservationService;

    @BeforeAll
    static void initializeTableMetadata() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "privacy-test"), Reservation.class);
    }

    @AfterEach
    void clearAuthentication() { SecurityContextHolder.clearContext(); }

    @ParameterizedTest
    @ValueSource(strings = {"STUDENT", "TEACHER", "ADMIN", "SYS_ADMIN"})
    void calendarKeepsOccupancyButProtectsOtherUsersDetails(String role) {
        authenticate(role);
        Reservation mine = reservation(1L);
        Reservation other = reservation(2L);
        when(reservationMapper.selectList(any())).thenReturn(List.of(mine, other));
        Equipment equipment = new Equipment();
        equipment.setId(9L);
        equipment.setName("测试设备");
        when(equipmentMapper.selectBatchIds(any())).thenReturn(List.of(equipment));
        when(userMapper.selectBatchIds(any())).thenAnswer(call -> {
            Set<Long> userIds = call.getArgument(0);
            assertEquals(role.endsWith("ADMIN") ? Set.of(1L, 2L) : Set.of(1L), userIds);
            return userIds.stream().map(id -> {
                SysUser user = new SysUser();
                user.setId(id);
                user.setNickname("用户" + id);
                return user;
            }).toList();
        });

        List<Reservation> result = calendar();
        assertSame(mine, result.get(0));
        assertEquals("私人用途", result.get(0).getPurpose());
        if (role.endsWith("ADMIN")) {
            assertSame(other, result.get(1));
            assertEquals("私人审批备注", result.get(1).getRemark());
        } else {
            assertPublicOccupancy(other, result.get(1));
            assertEquals("私人用途", other.getPurpose(), "脱敏不能修改数据库返回的原对象");
        }
    }

    @Test
    void anonymousCalendarDoesNotExposePrivateFields() {
        Reservation original = reservation(2L);
        when(reservationMapper.selectList(any())).thenReturn(List.of(original));
        assertPublicOccupancy(original, calendar().get(0));
        verifyNoInteractions(userMapper);
    }

    @ParameterizedTest
    @ValueSource(strings = {"STUDENT", "TEACHER", "ADMIN", "SYS_ADMIN"})
    void equipmentFiltersRecentReservationsBeforeApplyingLimit(String role) {
        authenticate(role);
        Equipment equipment = new Equipment();
        equipment.setId(9L);
        when(equipmentMapper.selectById(9L)).thenReturn(equipment);
        when(reservationMapper.selectList(any())).thenAnswer(call -> {
            LambdaQueryWrapper<Reservation> query = call.getArgument(0);
            String sql = query.getSqlSegment();
            assertTrue(sql.contains("equipment_id"));
            assertTrue(sql.contains("LIMIT 5"));
            assertEquals(!role.endsWith("ADMIN"), sql.contains("user_id"));
            assertTrue(query.getParamNameValuePairs().containsValue(9L));
            if (!role.endsWith("ADMIN")) assertTrue(query.getParamNameValuePairs().containsValue(1L));
            return List.of();
        });
        assertTrue(equipmentService.getById(9L).getRecentReservations().isEmpty());
        verify(reservationMapper).selectList(any());
    }

    @Test
    void anonymousEquipmentDetailDoesNotLoadReservationHistory() {
        Equipment equipment = new Equipment();
        equipment.setId(9L);
        when(equipmentMapper.selectById(9L)).thenReturn(equipment);
        assertTrue(equipmentService.getById(9L).getRecentReservations().isEmpty());
        verifyNoInteractions(reservationMapper, userMapper);
    }

    private List<Reservation> calendar() {
        return reservationService.calendar(9L, LocalDateTime.of(2026, 10, 1, 0, 0), LocalDateTime.of(2026, 11, 1, 0, 0));
    }

    private void authenticate(String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private Reservation reservation(long owner) {
        Reservation reservation = new Reservation();
        reservation.setId(100L + owner);
        reservation.setEquipmentId(9L);
        reservation.setUserId(owner);
        reservation.setStartTime(LocalDateTime.of(2026, 10, 24, 9, 0));
        reservation.setEndTime(reservation.getStartTime().plusHours(2));
        reservation.setStatus("APPROVED");
        reservation.setPurpose("私人用途");
        reservation.setRemark("私人审批备注");
        reservation.setBatchGroupId("私人分组");
        reservation.setBatchTitle("私人标题");
        reservation.setRescheduleReason("私人改签原因");
        reservation.setApprovedBy(8L);
        reservation.setApprovedTime(reservation.getStartTime().minusDays(1));
        reservation.setCheckInTime(reservation.getStartTime());
        reservation.setCheckOutTime(reservation.getEndTime());
        reservation.setFulfillStatus("COMPLETED");
        reservation.setViolationCounted(true);
        reservation.setCreateTime(reservation.getStartTime().minusDays(2));
        return reservation;
    }

    private void assertPublicOccupancy(Reservation original, Reservation visible) {
        assertNotSame(original, visible);
        assertEquals(original.getEquipmentId(), visible.getEquipmentId());
        assertEquals(original.getStartTime(), visible.getStartTime());
        assertEquals(original.getEndTime(), visible.getEndTime());
        assertEquals(original.getStatus(), visible.getStatus());
        assertEquals("其他用户", visible.getUserName());
        assertEquals("时段已占用", visible.getPurpose());
        Map<?, ?> fields = new ObjectMapper().findAndRegisterModules()
                .setSerializationInclusion(JsonInclude.Include.NON_NULL).convertValue(visible, Map.class);
        assertEquals(Set.of("equipmentId", "startTime", "endTime", "status", "equipmentName", "userName", "purpose"), fields.keySet());
    }
}
