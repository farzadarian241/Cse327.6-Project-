package com.haatbodol.patterns.facade;

import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Facade subsystem encapsulating {@code direct_chat_messages} deal-unlock messaging.
 */
@Component
public class DirectChatSubsystem {

    public void postDealUnlockMessage(
            Connection conn,
            long sessionId,
            long actorId,
            double agreedPrice,
            String listingTitle
    ) throws SQLException {
        String unlockMessage = String.format(
                "Deal locked at %s for \"%s\"! Direct Chat and verified contact details are now unlocked for safe campus handover.",
                formatTaka(agreedPrice),
                listingTitle
        );
        String insertChatSql = """
                INSERT INTO direct_chat_messages (session_id, sender_id, message_text, is_contact_revealed, sent_at)
                VALUES (?, ?, ?, 1, NOW())
                """;
        try (PreparedStatement ps = conn.prepareStatement(insertChatSql)) {
            ps.setLong(1, sessionId);
            ps.setLong(2, actorId);
            ps.setString(3, unlockMessage);
            ps.executeUpdate();
        }
    }

    private static String formatTaka(double amount) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.US);
        nf.setMaximumFractionDigits(2);
        return "\u09F3" + nf.format(amount);
    }
}
