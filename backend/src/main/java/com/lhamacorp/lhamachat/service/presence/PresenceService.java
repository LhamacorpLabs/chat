package com.lhamacorp.lhamachat.service.presence;

import com.lhamacorp.lhamachat.context.UserContextHolder;
import com.lhamacorp.lhamachat.domain.presence.ActiveDevice;
import com.lhamacorp.lhamachat.domain.presence.ReadPosition;
import com.lhamacorp.lhamachat.exception.BadRequestException;
import com.lhamacorp.lhamachat.repository.presence.ActiveDeviceRepository;
import com.lhamacorp.lhamachat.repository.presence.ReadPositionRepository;
import com.lhamacorp.lhamachat.service.chat.ChatService;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** What users have read and whether they are at a screen, so pushes can leave them alone. */
@Service
public class PresenceService {

    // Clients send a heartbeat every 30 seconds, so this tolerates one that is lost or late.
    static final Duration ACTIVE_FOR = Duration.ofSeconds(75);
    private static final Pattern DEVICE_ID = Pattern.compile("[A-Za-z0-9-]{1,64}");

    private final ReadPositionRepository readPositions;
    private final ActiveDeviceRepository activeDevices;
    private final ChatService chatService;

    public PresenceService(ReadPositionRepository readPositions,
                           ActiveDeviceRepository activeDevices,
                           ChatService chatService) {
        this.readPositions = readPositions;
        this.activeDevices = activeDevices;
        this.chatService = chatService;
    }

    public void markRead(String chatId, Instant lastReadAt) {
        if (lastReadAt == null) {
            throw new BadRequestException("lastReadAt is required");
        }
        String userId = UserContextHolder.get().id();
        chatService.validateChatMembership(chatId, userId);

        // A time in the future would count messages not sent yet as read.
        Instant now = Instant.now();
        readPositions.advance(chatId, userId, lastReadAt.isAfter(now) ? now : lastReadAt);
    }

    public void markActive(String deviceId) {
        String userId = UserContextHolder.get().id();
        activeDevices.save(new ActiveDevice(deviceKey(userId, deviceId), userId, Instant.now()));
    }

    public void markInactive(String deviceId) {
        activeDevices.deleteById(deviceKey(UserContextHolder.get().id(), deviceId));
    }

    /** The users who don't need a push: they are at a screen, or have read up to this time. */
    public Set<String> caughtUp(String chatId, List<String> userIds, Instant messageAt) {
        Set<String> caughtUp = new HashSet<>();
        activeDevices.findByUserIdInAndActiveAtGreaterThan(userIds, Instant.now().minus(ACTIVE_FOR))
                .forEach(device -> caughtUp.add(device.userId()));

        // MongoDB keeps milliseconds only.
        Instant sentAt = messageAt.truncatedTo(ChronoUnit.MILLIS);
        readPositions.findAllById(userIds.stream().map(userId -> ReadPosition.id(chatId, userId)).toList())
                .forEach(position -> {
                    if (!position.lastReadAt().isBefore(sentAt)) {
                        caughtUp.add(position.userId());
                    }
                });
        return caughtUp;
    }

    private static String deviceKey(String userId, String deviceId) {
        if (deviceId == null || !DEVICE_ID.matcher(deviceId).matches()) {
            throw new BadRequestException("Invalid device id");
        }
        return ActiveDevice.id(userId, deviceId);
    }
}
