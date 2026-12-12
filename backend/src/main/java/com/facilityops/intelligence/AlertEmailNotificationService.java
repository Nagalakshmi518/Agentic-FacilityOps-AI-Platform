package com.facilityops.intelligence;

import com.facilityops.governance.Alert;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Service
public class AlertEmailNotificationService {
    private static final Logger log = LoggerFactory.getLogger(AlertEmailNotificationService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final boolean enabled;
    private final String fromAddress;
    private final List<String> recipients;
    private final String smtpHost;

    public AlertEmailNotificationService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${app.alerts.email.enabled:false}") boolean enabled,
            @Value("${app.alerts.email.from:alerts@facilityops.local}") String fromAddress,
            @Value("${app.alerts.email.recipients:}") String recipientsCsv,
            @Value("${spring.mail.host:}") String smtpHost) {
        this.mailSenderProvider = mailSenderProvider;
        this.enabled = enabled;
        this.fromAddress = fromAddress;
        this.smtpHost = smtpHost;
        this.recipients = Arrays.stream(recipientsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
    }

    public String notifyIfEligible(Alert alert) {
        if (!enabled) {
            return "DISABLED";
        }
        if (recipients.isEmpty() || smtpHost == null || smtpHost.isBlank()) {
            log.warn("Alert email enabled, but SMTP host or recipients not configured.");
            return "SMTP_NOT_CONFIGURED";
        }
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            return "MAIL_SENDER_UNAVAILABLE";
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(fromAddress);
            msg.setTo(recipients.toArray(new String[0]));
            msg.setSubject(String.format("[FacilityOps %s] %s - %s",
                    alert.getSeverity(), alert.getSourceAgent(), alert.getTitle()));
            msg.setText(String.format(
                    "Facility: %s%nAgent: %s%nSeverity: %s%nTimestamp: %s%n%nDescription:%n%s",
                    alert.getFacility().getName(),
                    alert.getSourceAgent(),
                    alert.getSeverity(),
                    alert.getTriggeredAt(),
                    alert.getMessage()
            ));
            sender.send(msg);
            log.info("Sent alert email for alert {} to {} recipient(s)", alert.getId(), recipients.size());
            return "SENT";
        } catch (Exception ex) {
            log.error("Failed to send alert email for alert {}: {}", alert.getId(), ex.getMessage());
            return "FAILED: " + ex.getMessage();
        }
    }

    public Map<String, Object> getConfigStatus() {
        return Map.of(
                "emailEnabled", enabled,
                "smtpConfigured", smtpHost != null && !smtpHost.isBlank(),
                "recipientCount", recipients.size(),
                "fromAddress", fromAddress
        );
    }
}
