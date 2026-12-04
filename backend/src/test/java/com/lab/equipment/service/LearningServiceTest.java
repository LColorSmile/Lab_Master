package com.lab.equipment.service;
import com.lab.equipment.common.exception.BusinessException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.LocalDateTime;
import java.sql.Timestamp;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LearningServiceTest {
    JdbcTemplate db=mock(JdbcTemplate.class);
    LearningService service=new LearningService(db);
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    @ParameterizedTest @CsvSource({"-1,0","0,0","10,10","19,15","20,15","21,0","3600,0"})
    void readingCreditsOnlyRecentServerHeartbeat(int gap,int expected){
        LocalDateTime now=LocalDateTime.of(2026,11,23,12,0);
        assertEquals(expected,LearningService.credit(now.minusSeconds(gap),now));
    }
    @Test void pausedSessionDoesNotAccumulate(){assertEquals(0,LearningService.credit(null,LocalDateTime.now()));}
    @Test void unauthenticatedCannotReadLearning(){assertThrows(BusinessException.class,()->service.detail(1));verifyNoInteractions(db);}
    @Test void courseCannotBeEmpty(){assertThrows(BusinessException.class,()->service.configure(List.of()));verifyNoInteractions(db);}
    @Test void courseCannotSetShortReading(){assertThrows(BusinessException.class,()->service.configure(List.of(new LearningService.CourseItem(1L,1))));verifyNoInteractions(db);}
    @Test void missingReadingActionIsRejected(){assertThrows(BusinessException.class,()->service.read(1,1,new LearningService.Reading(null,null)));verifyNoInteractions(db);}
    private void login(){SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(7L,null,List.of()));when(db.queryForList("SELECT id FROM sys_user WHERE id=? AND deleted=0 FOR UPDATE",7L)).thenReturn(List.of(Map.of("id",7L)));}
    @Test void permanentBanCannotStart(){login();Map<String,Object> ban=new HashMap<>();ban.put("expire_time",null);when(db.queryForList("SELECT * FROM blacklist WHERE id=? AND user_id=? AND type='USER' FOR UPDATE",3L,7L)).thenReturn(List.of(ban));assertThrows(BusinessException.class,()->service.start(3));verify(db,never()).update(anyString(),any(Object[].class));}
    @Test void expiredBanCannotStart(){login();when(db.queryForList("SELECT * FROM blacklist WHERE id=? AND user_id=? AND type='USER' FOR UPDATE",3L,7L)).thenReturn(List.of(Map.of("expire_time",Timestamp.valueOf(LocalDateTime.now().minusDays(1)))));assertThrows(BusinessException.class,()->service.start(3));}
    @Test void otherUsersBanCannotStart(){login();when(db.queryForList("SELECT * FROM blacklist WHERE id=? AND user_id=? AND type='USER' FOR UPDATE",3L,7L)).thenReturn(List.of());assertThrows(BusinessException.class,()->service.start(3));}
}
