package model;

import java.time.LocalTime;

// A class the administrator wants to save. slotId is 0 for a new class.
// combined allows the teacher to teach the same session to another section at
// exactly the same time (one joint class).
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
