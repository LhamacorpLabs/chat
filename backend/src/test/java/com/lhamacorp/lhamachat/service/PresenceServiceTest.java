package com.lhamacorp.lhamachat.service;

import com.lhamacorp.lhamachat.context.UserContext;
import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.presence.ActiveDevice;
import com.lhamacorp.lhamachat.domain.presence.ReadPosition;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.exception.ForbiddenException;
import com.lhamacorp.lhamachat.repository.presence.ActiveDeviceRepository;
import com.lhamacorp.lhamachat.repository.presence.ReadPositionRepository;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import com.lhamacorp.lhamachat.service.presence.PresenceService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PresenceServiceTest {

    private final ReadPositionRepository readPositions = mock(ReadPositionRepository.class);
    private final ActiveDeviceRepository activeDevices = mock(ActiveDeviceRepository.class);
    private final ChatService chatService = mock(ChatService.class);
    private final PresenceService service = new PresenceService(readPositions, activeDevices, chatService);

    @BeforeEach
    void setUp() {
        UserContextHolder.set(new UserContext("u1", "alice", List.of()));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void countsActiveAndReadUsersAsCaughtUp() {
        Instant sentAt = Instant.parse("2026-01-01T10:00:00.123456Z");
        Instant stored = Instant.parse("2026-01-01T10:00:00.123Z");
        when(activeDevices.findByUserIdInAndActiveAtGreaterThan(any(), any()))
                .thenReturn(List.of(new ActiveDevice("active:d1", "active", Instant.now())));
        when(readPositions.findAllById(any())).thenReturn(List.of(
                new ReadPosition("c1:read", "c1", "read", stored),
                new ReadPosition("c1:behind", "c1", "behind", stored.minusMillis(1))));

        assertEquals(Set.of("active", "read"),
                service.caughtUp("c1", List.of("active", "read", "behind", "new"), sentAt));
    }

    @Test
    void neverRecordsAReadTimeInTheFuture() {
        service.markRead("c1", Instant.now().plusSeconds(3600));

        ArgumentCaptor<Instant> readAt = ArgumentCaptor.forClass(Instant.class);
        verify(readPositions).advance(eq("c1"), eq("u1"), readAt.capture());
        assertFalse(readAt.getValue().isAfter(Instant.now()));
    }

    @Test
    void onlyMembersCanMarkAChatRead() {
        when(chatService.validateChatMembership("c1", "u1")).thenThrow(new ForbiddenException("no"));

        assertThrows(ForbiddenException.class, () -> service.markRead("c1", Instant.now()));
        verifyNoInteractions(readPositions);
    }

    @Test
    void keepsDevicesPerUser() {
        service.markInactive("d1");

        verify(activeDevices).deleteById("u1:d1");
        assertThrows(BadRequestException.class, () -> service.markActive("a:b"));
        assertThrows(BadRequestException.class, () -> service.markActive("x".repeat(65)));
        verify(activeDevices, never()).save(any());
    }
}
