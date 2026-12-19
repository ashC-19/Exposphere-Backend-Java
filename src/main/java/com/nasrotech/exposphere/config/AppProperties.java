package com.nasrotech.exposphere.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

/**
 * Typed access to the {@code app.*} settings in application.properties.
 * Add a nested class per feature area instead of scattering {@code @Value} fields.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private OpenApi openapi = new OpenApi();
    private Cors cors = new Cors();
    private Enquiries enquiries = new Enquiries();
    private Mail mail = new Mail();
    private Security security = new Security();
    private Media media = new Media();
    private Content content = new Content();

    @Getter
    @Setter
    public static class OpenApi {
        private String title = "API";
        private String description = "";
        private String version = "v1";
        private String contactName;
        private String contactEmail;
        /** Public base URL shown in Swagger. Empty means "use the request URL". */
        private String serverUrl;
    }

    @Getter
    @Setter
    public static class Cors {
        /** Exact origins only (scheme, host and port). Wildcards are rejected at startup by WebConfig. */
        private List<String> allowedOrigins = List.of("http://localhost:3000", "http://localhost:3001");
        private List<String> allowedMethods = List.of("GET", "POST", "PUT", "DELETE", "OPTIONS");
        /** Origins of the admin app: the only ones that may send the session cookie to /api/v1/auth and /admin. */
        private List<String> adminOrigins = List.of("http://localhost:3001");
    }

    @Getter
    @Setter
    public static class Enquiries {
        /** Real online enquiries (ENQUIRIES_ENABLED). Off until the Privacy Policy is approved (Q-3.5-1). */
        private boolean enabled = false;
        /** Version of the Privacy Policy the visitor agrees to; stamped by the server on every enquiry (R-3). */
        private String privacyPolicyVersion = "draft-2026-12";
        /** Largest accepted request body for POST /api/v1/enquiries, in bytes. */
        private int maxRequestBytes = 16 * 1024;
        /** Shortest time a person needs to fill in the form; faster submissions are asked to send again (R-2). */
        private long minFillTimeMs = 3_000;
        /** Per-address limits (3.3): enquiries per short window and per day. */
        private int limitPerTenMinutes = 5;
        private int limitPerDay = 20;
        /** Days an enquiry is kept before the daily purge deletes it (Q-4.2-3). 0 = purge off (until the client sets it). */
        private int retentionDays = 0;
    }

    @Getter
    @Setter
    public static class Mail {
        /** Real sending (MAIL_ENABLED). Off: emails are only logged by reference (development). */
        private boolean enabled = false;
        /** Sender address (ENQUIRY_MAIL_FROM); required when enabled. */
        private String from;
        /** Internal recipients of new-enquiry notifications (ENQUIRY_NOTIFY_TO, comma-separated); no default. */
        private List<String> notifyTo = List.of();
    }

    /** Admin sign-in (4.1, Q-4.1-1). */
    @Getter
    @Setter
    public static class Security {
        /** BCrypt cost; 12 in production (about 0.25 s per check). Tests use 4 for speed. */
        private int bcryptStrength = 12;
        /** Failed sign-ins in a row before the account is locked, and for how long. */
        private int maxFailedSignIns = 5;
        private int lockMinutes = 15;
        /** Sessions end this many hours after sign-in even when active (idle limit: server.servlet.session.timeout). */
        private int absoluteSessionHours = 8;
        /** Failed sign-ins per network address. */
        private int signInLimitPerTenMinutes = 10;
        private int signInLimitPerDay = 100;
    }

    /** Media library (5.1): where files are kept and what an upload may be. */
    @Getter
    @Setter
    public static class Media {
        /** Local folder for media files (development; a cloud adapter follows in Phase 7). Git-ignored. */
        private String dir = "./media";
        private long maxBytes = 20L * 1024 * 1024;
        private int maxSide = 8000;
        private int minLongSide = 1200;
    }

    /** Projects and gallery (5.2). */
    @Getter
    @Setter
    public static class Content {
        /**
         * true only on development systems: placeholder (fictional) records may be published and appear in the
         * public APIs, marked placeholder. Production keeps the default false (X5-1).
         */
        private boolean showPlaceholders = false;
        /** Secret for signed preview links; empty = a random one per start (links end at a restart). */
        private String previewSecret = "";
        private int previewMinutes = 30;
        /** Databases the development seed may write to (TC-5.2-12). */
        private List<String> seedDatabases = List.of("exposphere");
        /**
         * Hosted demo on a host without a persistent disk (Render free plan): after start-up, seed the sample content
         * if there is none, else re-create missing sample photos under their existing keys. Never for the real launch.
         */
        private boolean demoSampleContent = false;
        /** Folder with seed-content.json and images/ (the image has it at /app/dev-seed). */
        private String seedFolder = "dev-seed";
    }
}
