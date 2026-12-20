package model;

import java.time.LocalTime;

public record SlotRequest(
        int slotId,
        int offeringId,
        int labTheoryId,
        int teacherId,
        String dayOfWeek,
        LocalTime startTime,
        LocalTime endTime,
        boolean combined) {
}
