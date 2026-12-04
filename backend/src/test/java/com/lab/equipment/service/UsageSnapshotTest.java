package com.lab.equipment.service;

import com.lab.equipment.entity.Equipment;
import com.lab.equipment.mapper.EquipmentMapper;
import com.lab.equipment.mapper.ReservationMapper.EquipmentUsage;
import com.lab.equipment.task.UsageSnapshotTask;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UsageSnapshotTest {
    @Test
    void snapshotUsesSharedStatisticsWithoutOverwritingEquipmentStatus() {
        EquipmentMapper mapper = mock(EquipmentMapper.class);
        EquipmentUsageService usage = mock(EquipmentUsageService.class);
        Equipment equipment = new Equipment();
        equipment.setId(9L);
        equipment.setStatus("IDLE");
        equipment.setName("原设备名称");
        EquipmentUsage stats = new EquipmentUsage();
        stats.setEquipmentId(9L);
        stats.setReservationCount(2);
        stats.setTotalHours(1.5);
        when(mapper.selectList(any())).thenReturn(List.of(equipment));
        when(usage.summarize(List.of(9L))).thenReturn(Map.of(9L, stats));
        new UsageSnapshotTask(mapper, usage).refreshUsageSnapshot();
        ArgumentCaptor<Equipment> saved = ArgumentCaptor.forClass(Equipment.class);
        verify(mapper).updateById(saved.capture());
        assertEquals(2, saved.getValue().getTotalReservations());
        assertEquals(1.5, saved.getValue().getTotalUsageHours());
        assertEquals(LocalDate.now(), saved.getValue().getUsageSnapshotDate());
        assertNull(saved.getValue().getStatus());
        assertNull(saved.getValue().getName());
    }
}
