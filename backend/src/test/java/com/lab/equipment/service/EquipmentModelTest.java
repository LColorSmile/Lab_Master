package com.lab.equipment.service;

import com.lab.equipment.common.exception.BusinessException;
import com.lab.equipment.entity.Equipment;
import com.lab.equipment.mapper.EquipmentMapper;
import com.lab.equipment.service.impl.EquipmentServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EquipmentModelTest {
    @Mock EquipmentMapper equipmentMapper;
    @InjectMocks EquipmentServiceImpl service;

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"S-3000", "测试型号"})
    void createNormalizesOnlyMissingModel(String model) {
        Equipment input = new Equipment();
        input.setModel(model);
        service.create(input);
        verify(equipmentMapper).insert(input);
        assertEquals(model == null ? "" : model, input.getModel());
    }

    @Test
    void acceptsHundredCharacterBoundary() {
        Equipment input = new Equipment();
        input.setModel("型".repeat(100));
        service.create(input);
        verify(equipmentMapper).insert(input);
        assertEquals("型".repeat(100), input.getModel());
    }

    @Test
    void rejectsOversizedModelBeforeInsert() {
        Equipment input = new Equipment();
        input.setModel("型".repeat(101));
        BusinessException error = assertThrows(BusinessException.class, () -> service.create(input));
        assertEquals(4002, error.getCode());
        assertEquals("设备型号不能超过100个字符", error.getMessage());
        verifyNoInteractions(equipmentMapper);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"NEW-100"})
    void updateKeepsOmittedFieldDistinctFromExplicitClear(String model) {
        Equipment existing = new Equipment();
        existing.setModel("OLD-100");
        when(equipmentMapper.selectById(1L)).thenReturn(existing);
        Equipment input = new Equipment();
        input.setModel(model);
        service.update(1L, input);
        verify(equipmentMapper).updateById(input);
        assertEquals(model, input.getModel());
    }

    @Test
    void rejectsOversizedModelBeforeUpdate() {
        when(equipmentMapper.selectById(1L)).thenReturn(new Equipment());
        Equipment input = new Equipment();
        input.setModel("X".repeat(101));
        BusinessException error = assertThrows(BusinessException.class, () -> service.update(1L, input));
        assertEquals(4002, error.getCode());
        verify(equipmentMapper, never()).updateById(any(Equipment.class));
    }
}
