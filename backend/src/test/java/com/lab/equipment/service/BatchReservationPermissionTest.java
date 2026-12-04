package com.lab.equipment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lab.equipment.controller.ReservationController;
import com.lab.equipment.mapper.SysUserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

@SpringJUnitConfig(BatchReservationPermissionTest.Config.class)
class BatchReservationPermissionTest {
    @Configuration @EnableMethodSecurity
    static class Config {
        @Bean ReservationService reservations() { return mock(ReservationService.class); }
        @Bean ReservationController controller(ReservationService service) {
            return new ReservationController(service, mock(SysUserMapper.class), new ObjectMapper());
        }
    }
    @Autowired ReservationController controller;
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    private void authenticate(String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                1L,null,List.of(new SimpleGrantedAuthority("ROLE_"+role))));
    }
    @ParameterizedTest @ValueSource(strings={"STUDENT","TEACHER","ADMIN","SYS_ADMIN"})
    void ordinaryAndExistingRolesCanSubmitBatch(String role) {
        authenticate(role);
        assertDoesNotThrow(()->controller.batchCreate(Map.of("reservations",List.of(Map.of("equipmentId",1L),Map.of("equipmentId",2L)))));
    }
    @Test void unknownRoleRemainsForbidden() {
        authenticate("UNKNOWN");
        assertThrows(AccessDeniedException.class,()->controller.batchCreate(Map.of("reservations",List.of(Map.of("equipmentId",1L)))));
    }
}
