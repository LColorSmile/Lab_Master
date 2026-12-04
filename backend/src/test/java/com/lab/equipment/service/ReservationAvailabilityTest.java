package com.lab.equipment.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.lab.equipment.ai.AiService;
import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.entity.*;
import com.lab.equipment.mapper.*;
import com.lab.equipment.service.impl.ReservationServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationAvailabilityTest {
    @Mock ReservationMapper reservationMapper;
    @Mock SysUserMapper userMapper;
    @Mock AiService aiService;
    @Mock EquipmentMapper equipmentMapper;
    @Mock BlacklistMapper blacklistMapper;
    @Mock ReservationRulesMapper rulesMapper;
    @Mock BlacklistRulesMapper blacklistRulesMapper;
    @InjectMocks ReservationServiceImpl service;

    @BeforeAll
    static void initializeMetadata() {
        for (Class<?> type : List.of(Reservation.class, Blacklist.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), type.getName()), type);
        }
    }

    @BeforeEach
    void authenticate() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("ROLE_TEACHER"))));
        when(userMapper.lockUser(1L)).thenReturn(1L);
    }

    @AfterEach
    void clearAuthentication() { SecurityContextHolder.clearContext(); }

    @ParameterizedTest
    @CsvSource({"create,FAULT", "create,DISABLED", "create,UNKNOWN",
            "batch,FAULT", "batch,DISABLED", "batch,UNKNOWN",
            "reschedule,FAULT", "reschedule,DISABLED", "reschedule,UNKNOWN"})
    void unavailableEquipmentCannotBeBooked(String operation, String status) {
        equipment(9L, status);
        Reservation request = reservation(9L);
        BusinessException error = assertThrows(BusinessException.class, () -> book(operation, request));
        assertTrue(error.getMessage().contains("不可预约"));
        verify(reservationMapper, never()).insert(any(Reservation.class));
        verify(reservationMapper, never()).updateById(any(Reservation.class));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void missingStatusCannotBeBooked(String status) {
        equipment(9L, status);
        assertThrows(BusinessException.class, () -> service.create(reservation(9L)));
        verify(reservationMapper, never()).insert(any(Reservation.class));
    }

    @ParameterizedTest
    @CsvSource({"create,IDLE", "create,WORKING", "batch,IDLE", "batch,WORKING",
            "reschedule,IDLE", "reschedule,WORKING"})
    void normalEquipmentKeepsUserSelectedTimes(String operation, String status) {
        equipment(9L, status);
        Reservation request = reservation(9L);
        LocalDateTime start = request.getStartTime();
        LocalDateTime end = request.getEndTime();
        book(operation, request);
        ArgumentCaptor<Reservation> saved = ArgumentCaptor.forClass(Reservation.class);
        if ("reschedule".equals(operation)) {
            verify(reservationMapper).updateById(saved.capture());
        } else {
            verify(reservationMapper).insert(saved.capture());
        }
        assertEquals(start, saved.getValue().getStartTime());
        assertEquals(end, saved.getValue().getEndTime());
        InOrder order = inOrder(equipmentMapper);
        order.verify(equipmentMapper).lockEquipment(9L);
        order.verify(equipmentMapper).selectById(9L);
    }

    @Test
    void mixedBatchIsRejectedBeforeAnyReservationIsInserted() {
        equipment(9L, "IDLE");
        equipment(10L, "FAULT");
        assertThrows(BusinessException.class, () -> service.batchCreate(
                List.of(reservation(9L), reservation(10L)), "实验"));
        verify(reservationMapper, never()).insert(any(Reservation.class));
    }

    @Test
    void missingEquipmentCannotBeBooked() {
        when(equipmentMapper.lockEquipment(9L)).thenReturn(null);
        assertThrows(BusinessException.class, () -> service.create(reservation(9L)));
        verify(equipmentMapper, never()).selectById(any());
        verify(reservationMapper, never()).insert(any(Reservation.class));
    }

    @Test
    void studentBatchUsesCurrentOwnerAndSharedGroup() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))));
        equipment(9L, "IDLE"); equipment(10L, "IDLE");
        List<Reservation> result=service.batchCreate(List.of(reservation(9L),reservation(10L)), "实验");
        assertEquals(2,result.size());
        assertEquals(result.get(0).getBatchGroupId(),result.get(1).getBatchGroupId());
        assertTrue(result.stream().allMatch(r->r.getUserId().equals(1L)));
        verify(reservationMapper,times(2)).insert(any(Reservation.class));
    }

    @Test
    void studentBatchStillHonorsDisabledBatchRule() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))));
        equipment(9L, "IDLE"); equipment(10L, "IDLE");
        ReservationRules rules=new ReservationRules();rules.setEnableBatch(0);
        when(rulesMapper.selectById(1)).thenReturn(rules);
        assertThrows(BusinessException.class,()->service.batchCreate(List.of(reservation(9L),reservation(10L)),"实验"));
        verify(reservationMapper,never()).insert(any(Reservation.class));
    }

    private void equipment(Long id, String status) {
        Equipment equipment = new Equipment();
        equipment.setId(id);
        equipment.setStatus(status);
        when(equipmentMapper.lockEquipment(id)).thenReturn(id);
        when(equipmentMapper.selectById(id)).thenReturn(equipment);
    }

    private Reservation reservation(Long equipmentId) {
        Reservation request = new Reservation();
        request.setId(5L);
        request.setUserId(1L);
        request.setEquipmentId(equipmentId);
        request.setStatus("PENDING");
        request.setStartTime(LocalDateTime.now().plusDays(1).withHour(13).withMinute(17).withSecond(0).withNano(0));
        request.setEndTime(request.getStartTime().plusMinutes(73));
        request.setPurpose("实验");
        return request;
    }

    private void book(String operation, Reservation request) {
        switch (operation) {
            case "create" -> service.create(request);
            case "batch" -> service.batchCreate(List.of(request), "实验");
            case "reschedule" -> {
                Reservation existing = reservation(request.getEquipmentId());
                existing.setStartTime(request.getStartTime().plusDays(1));
                existing.setEndTime(request.getEndTime().plusDays(1));
                when(reservationMapper.selectById(5L)).thenReturn(existing);
                service.reschedule(5L, request.getStartTime(), request.getEndTime(), "调整计划");
            }
            default -> throw new IllegalArgumentException(operation);
        }
    }
}
