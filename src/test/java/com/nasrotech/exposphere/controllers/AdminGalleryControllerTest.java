package com.nasrotech.exposphere.controllers;

import static com.nasrotech.exposphere.support.AdminTestSupport.createUser;
import static com.nasrotech.exposphere.support.AdminTestSupport.signedIn;
import static com.nasrotech.exposphere.support.AdminTestSupport.withCsrf;
import static com.nasrotech.exposphere.support.ContentTestData.asset;
import static com.nasrotech.exposphere.support.ContentTestData.galleryItem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nasrotech.exposphere.enums.AdminRole;
import com.nasrotech.exposphere.repositories.AdminUserRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Sub-module 5.2: gallery items through the same workflow and publish rules. Rolls back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminGalleryControllerTest {

    static final String URL = "/api/v1/admin/gallery";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper json;
    @Autowired private AdminUserRepository users;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JdbcTemplate jdbc;

    private MockHttpSession staff;
    private MockHttpSession admin;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("DELETE FROM gallery_items");
        staff = signedIn(mockMvc, json, createUser(users, encoder, AdminRole.STAFF));
        admin = signedIn(mockMvc, json, createUser(users, encoder, AdminRole.ADMIN));
    }

    private ResultActions send(MockHttpSession session, MockHttpServletRequestBuilder request, Object body)
            throws Exception {
        return mockMvc.perform(withCsrf(mockMvc, json, session, request).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).path("respBody").get(0);
    }

    private JsonNode act(MockHttpSession who, JsonNode item, String action) throws Exception {
        return body(send(who, post(URL + "/" + item.path("id").asLong() + "/actions"),
                Map.of("action", action, "version", item.path("version").asLong())).andExpect(status().isOk()));
    }

    private JsonNode published(long asset) throws Exception {
        JsonNode item = body(send(staff, post(URL), galleryItem(asset)).andExpect(status().isCreated()));
        item = act(staff, item, "SUBMIT");
        item = act(admin, item, "APPROVE");
        return act(admin, item, "PUBLISH");
    }

    @Test
    void createsChecksPublishesAndOrders() throws Exception {
        JsonNode first = published(asset(jdbc, "Guests under a floral canopy"));
        JsonNode second = published(asset(jdbc, "A lit mandap"));
        assertThat(first.path("status").asText()).isEqualTo("PUBLISHED");
        mockMvc.perform(get("/api/v1/gallery")).andExpect(jsonPath("$.respBody.length()").value(2));

        send(admin, put(URL + "/order"), Map.of("ids", List.of(second.path("id").asLong(), first.path("id").asLong())))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/gallery"))
                .andExpect(jsonPath("$.respBody[0].id").value(second.path("id").asLong()))
                .andExpect(jsonPath("$.respBody[0].image.alt").value("A lit mandap"));

        Map<String, Object> bad = galleryItem(999_999);
        bad.put("category", "space");
        send(staff, post(URL), bad)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("assetId", "category")));
    }

    @Test
    void publishRulesApplyToGalleryImagesToo() throws Exception {
        Map<String, Object> noAlt = galleryItem(asset(jdbc, null));
        noAlt.remove("permission");
        JsonNode item = body(send(staff, post(URL), noAlt).andExpect(status().isCreated()));
        item = act(staff, item, "SUBMIT");
        item = act(admin, item, "APPROVE");
        send(admin, post(URL + "/" + item.path("id").asLong() + "/actions"),
                Map.of("action", "PUBLISH", "version", item.path("version").asLong()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("assetId", "permission")));

        JsonNode stock = body(send(staff, post(URL), galleryItem(asset(jdbc, "Stock crowd", true))));
        stock = act(staff, stock, "SUBMIT");
        stock = act(admin, stock, "APPROVE");
        send(admin, post(URL + "/" + stock.path("id").asLong() + "/actions"),
                Map.of("action", "PUBLISH", "version", stock.path("version").asLong()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("assetId"));
    }

    @Test
    void liveItemsMustBeUnpublishedBeforeChangesOrDeletion() throws Exception {
        JsonNode item = published(asset(jdbc, "Runners at dawn"));
        String path = URL + "/" + item.path("id").asLong();
        Map<String, Object> change = galleryItem(item.path("asset").path("id").asLong());
        change.put("version", item.path("version").asLong());
        send(staff, put(path), change)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("Unpublish this image before changing it."));
        mockMvc.perform(withCsrf(mockMvc, json, staff, delete(path))).andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(mockMvc, json, admin, delete(path))).andExpect(status().isBadRequest());
        item = act(admin, item, "UNPUBLISH");
        mockMvc.perform(withCsrf(mockMvc, json, admin, delete(path))).andExpect(status().isOk());
    }
}
