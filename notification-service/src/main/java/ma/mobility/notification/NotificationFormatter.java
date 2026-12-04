package ma.mobility.notification;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Transforme un événement de la saga en phrase lisible.
 * Extraction volontairement minimale : on lit le champ "type" du JSON (ou "eventType" / "event") et la clé du
 * message (sagaId). À remplacer par une vraie classe d'événement quand le format de la saga est figé.
 */
final class NotificationFormatter {

    private static final Pattern TYPE = Pattern.compile("\"(?:type|eventType|event)\"\\s*:\\s*\"([^\"]+)\"");

    private NotificationFormatter() { }

    static String describe(String sagaId, String payload) {
        String type = "INCONNU";
        if (payload != null) {
            Matcher m = TYPE.matcher(payload);
            if (m.find()) type = m.group(1);
        }
        return "NOTIFICATION [" + type + "] saga=" + sagaId + " : " + message(type) + " | " + payload;
    }

    private static String message(String type) {
        String t = type.toUpperCase(Locale.ROOT);
        if (t.contains("CONFIRM") || t.contains("COMPLETED")) return "votre voyage est confirmé";
        if (t.contains("FAILED_MANUAL")) return "un problème d'annulation demande une vérification";
        if (t.contains("FAIL") || t.contains("COMPENSAT") || t.contains("CANCEL")) return "votre réservation a été annulée, rien n'a été débité";
        if (t.contains("HOLD")) return "vos places sont maintenues provisoirement";
        return "événement reçu";
    }
}
