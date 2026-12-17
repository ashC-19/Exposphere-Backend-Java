package com.nasrotech.exposphere.utils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.enums.EnquiryType;
import com.nasrotech.exposphere.exceptions.EnquiryValidationException;
import com.nasrotech.exposphere.models.EnquiryRequest;
import com.nasrotech.exposphere.models.ValidatedEnquiry;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Sub-module 3.2: server validation mirrors the web form (TC-3.2-03, 04, 05, 13, 15, 16). */
public class EnquiryValidatorTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    // 15 Dec 2026, 12:00 in India
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-15T06:30:00Z"), ZoneOffset.UTC);
    private final EnquiryValidator validator = new EnquiryValidator(CLOCK);

    static JsonNode sharedCases() throws IOException {
        try (InputStream in = EnquiryValidatorTest.class.getResourceAsStream("/enquiry/validation-cases.json")) {
            return JSON.readTree(in);
        }
    }

    static Stream<Arguments> cases() throws IOException {
        List<Arguments> list = new ArrayList<>();
        sharedCases().get("cases").forEach(c -> list.add(Arguments.of(c.get("name").asText(), c)));
        return list.stream();
    }

    public static EnquiryRequest valid() {
        EnquiryRequest request = new EnquiryRequest();
        request.setEnquiryType("general");
        request.setFullName("Asha Rao");
        request.setEmail("asha@example.com");
        request.setMessage("We would like to plan a launch event.");
        request.setIdempotencyKey(UUID.randomUUID().toString());
        request.setConsent(true);
        return request;
    }

    private static EnquiryRequest fromCase(JsonNode input) {
        EnquiryRequest request = JSON.convertValue(input, EnquiryRequest.class);
        request.setIdempotencyKey(UUID.randomUUID().toString());
        request.setConsent(true);
        return request;
    }

    private Map<String, String> errorsOf(EnquiryRequest request) {
        try {
            validator.validate(request);
            return Map.of();
        } catch (EnquiryValidationException e) {
            return e.getFieldErrors();
        }
    }

    @ParameterizedTest(name = "{0}") // TC-3.2-04, TC-3.2-16
    @MethodSource("cases")
    void sharedCase(String name, JsonNode c) throws IOException {
        JsonNode messages = sharedCases().get("messages");
        Map<String, String> expected = new LinkedHashMap<>();
        if (c.has("errors")) {
            c.get("errors").properties().forEach(e -> expected.put(e.getKey(), messages.get(e.getValue().asText()).asText()));
        }
        assertThat(errorsOf(fromCase(c.get("input")))).isEqualTo(expected);
        assertThat(expected.isEmpty()).isEqualTo(c.get("valid").asBoolean());
    }

    @ParameterizedTest(name = "{0}") // TC-5.6-06: the project context kept or dropped as on the web
    @MethodSource("cases")
    void sharedCaseProjectContext(String name, JsonNode c) {
        if (!c.has("expectContextProject")) {
            return;
        }
        JsonNode expected = c.get("expectContextProject");
        assertThat(validator.validate(fromCase(c.get("input"))).getContextProject())
                .isEqualTo(expected.isNull() ? null : expected.asText());
    }

    @Test // TC-5.6-05: a well-formed project slug is kept for any enquiry type; anything else is dropped, never an error
    void contextProjectIsKeptOnlyWhenWellFormed() {
        EnquiryRequest request = valid();
        request.setContextProject("  summit-2026 ");
        assertThat(validator.validate(request).getContextProject()).isEqualTo("summit-2026");
        request.setContextProject("Not A Slug!");
        assertThat(validator.validate(request).getContextProject()).isNull();
        request.setContextProject("a".repeat(121));
        assertThat(validator.validate(request).getContextProject()).isNull();
        request.setContextProject("");
        assertThat(validator.validate(request).getContextProject()).isNull();
    }

    @Test // TC-3.2-16: the same messages and services as the web
    void messagesAndServicesMatchTheSharedFile() throws IOException {
        JsonNode shared = sharedCases();
        Map<String, String> messages = new LinkedHashMap<>();
        shared.get("messages").properties().forEach(e -> messages.put(e.getKey(), e.getValue().asText()));
        assertThat(EnquiryValidator.MESSAGES).isEqualTo(messages);
        List<String> slugs = new ArrayList<>();
        shared.get("serviceSlugs").forEach(s -> slugs.add(s.asText()));
        assertThat(EnquiryValidator.SERVICE_SLUGS).containsExactlyElementsOf(slugs);
    }

    @Test // TC-3.2-01: values are trimmed and typed
    void returnsTrimmedTypedValues() {
        EnquiryRequest request = valid();
        request.setEnquiryType("event");
        request.setFullName("  Asha Rao ");
        request.setService("corporate-events");
        request.setEventDate("2027-03-14");
        request.setBudget("  ₹10–15 lakh ");
        ValidatedEnquiry result = validator.validate(request);
        assertThat(result.getEnquiryType()).isEqualTo(EnquiryType.EVENT);
        assertThat(result.getFullName()).isEqualTo("Asha Rao");
        assertThat(result.getServiceSlug()).isEqualTo("corporate-events");
        assertThat(result.getEventDate()).isEqualTo(LocalDate.of(2027, 3, 14));
        assertThat(result.getBudget()).isEqualTo("₹10–15 lakh");
        assertThat(result.getIdempotencyKey()).isEqualTo(UUID.fromString(request.getIdempotencyKey()));
    }

    @Test // TC-3.2-02: fields of other types are ignored, never stored
    void fieldsOfOtherTypesAreDropped() {
        EnquiryRequest request = valid(); // general
        request.setService("corporate-events");
        request.setEventLocation("x".repeat(500)); // would be too long if it counted
        request.setPartnershipType("Sponsorship");
        ValidatedEnquiry result = validator.validate(request);
        assertThat(result.getServiceSlug()).isNull();
        assertThat(result.getEventLocation()).isNull();
        assertThat(result.getPartnershipType()).isNull();
    }

    @Test // TC-3.2-05
    void unknownServiceIsDropped() {
        EnquiryRequest request = valid();
        request.setEnquiryType("proposal");
        request.setService("space-tourism");
        assertThat(validator.validate(request).getServiceSlug()).isNull();
    }

    @Test // empty optional values are stored as null, not ""
    void blankOptionalValuesBecomeNull() {
        EnquiryRequest request = valid();
        request.setPhone("   ");
        request.setOrganisation("");
        ValidatedEnquiry result = validator.validate(request);
        assertThat(result.getPhone()).isNull();
        assertThat(result.getOrganisation()).isNull();
    }

    @Test // TC-3.2-03: one error per missing required field
    void missingRequiredFields() {
        EnquiryValidationException e = catchThrowableOfType(EnquiryValidationException.class,
                () -> validator.validate(new EnquiryRequest()));
        assertThat(e.getFieldErrors()).containsOnlyKeys(
                "enquiryType", "fullName", "email", "message", "idempotencyKey", "consent");
        assertThat(e.getFieldErrors().get("enquiryType")).isEqualTo("Choose what your enquiry is about");
    }

    @Test
    void unknownEnquiryType() {
        EnquiryRequest request = valid();
        request.setEnquiryType("wedding");
        assertThat(errorsOf(request)).containsOnlyKeys("enquiryType");
    }

    @Test
    void idempotencyKeyMustBeAUuid() {
        EnquiryRequest request = valid();
        request.setIdempotencyKey("12345");
        assertThat(errorsOf(request)).containsOnlyKeys("idempotencyKey");
    }

    @Test // TC-3.2-13
    void consentMustBeGiven() {
        EnquiryRequest request = valid();
        request.setConsent(false);
        assertThat(errorsOf(request)).containsEntry("consent", "Please agree to the Privacy Policy to send your enquiry");
        request.setConsent(null);
        assertThat(errorsOf(request)).containsOnlyKeys("consent");
    }

    @Test // TC-3.2-15 (R-4): today and yesterday in India are accepted
    void todayAndYesterdayInIndiaAreAccepted() {
        EnquiryRequest request = valid();
        request.setEnquiryType("event");
        request.setEventDate("2026-12-15");
        assertThat(errorsOf(request)).isEmpty();
        request.setEventDate("2026-12-14");
        assertThat(errorsOf(request)).isEmpty();
    }

    @Test // TC-3.2-15 (R-4)
    void twoDaysAgoIsRejected() {
        EnquiryRequest request = valid();
        request.setEnquiryType("proposal");
        request.setProposalDeadline("2026-12-13");
        assertThat(errorsOf(request)).containsOnlyKeys("proposalDeadline");
    }

    @Test // R-4: India's date, not UTC: 15 Dec 20:00 UTC is already 16 Dec in India
    void todayFollowsIndiaTime() {
        EnquiryValidator lateEvening = new EnquiryValidator(
                Clock.fixed(Instant.parse("2026-12-15T20:00:00Z"), ZoneOffset.UTC));
        EnquiryRequest request = valid();
        request.setEnquiryType("event");
        request.setEventDate("2026-12-14"); // two days before 16 Dec
        assertThatThrownBy(() -> lateEvening.validate(request)).isInstanceOf(EnquiryValidationException.class);
    }

    @Test
    void impossibleDateIsRejected() {
        EnquiryRequest request = valid();
        request.setEnquiryType("event");
        request.setEventDate("2027-02-30");
        assertThat(errorsOf(request)).containsOnlyKeys("eventDate");
    }

    @Test // trims like the web (JavaScript trim also removes no-break spaces)
    void trimsLikeJavaScript() {
        assertThat(EnquiryValidator.text("\u00A0\uFEFF Asha\u2003\n")).isEqualTo("Asha");
    }
}
