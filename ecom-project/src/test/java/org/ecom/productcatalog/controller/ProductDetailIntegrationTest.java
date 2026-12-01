package org.ecom.productcatalog.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests for GET /api/products/{id} (EPMCDMETST-75162) against the real DataSeeder dataset.
 * Complements {@link ProductDetailTest} (test-owned data): this class covers detail/list JSON parity (FR-3, NFR-1),
 * the exact field set the frontend contract relies on, the read-only rule (FR-8) and Long boundary ids (FR-5).
 * Seeded ids are discovered from the list endpoint, never hard-coded.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ProductDetailIntegrationTest {

    @Autowired
    private MockMvc mvc;
    private final ObjectMapper mapper = new ObjectMapper();

    private JsonNode json(String url) throws Exception {
        return mapper.readTree(mvc.perform(get(url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private JsonNode seededList() throws Exception {
        return json("/api/products?size=100").get("items");
    }

    private static Set<String> fieldNames(JsonNode node) {
        Set<String> names = new TreeSet<>();
        node.fieldNames().forEachRemaining(names::add);
        return names;
    }

    @Test
    void everySeededProductDetailEqualsItsListItem() throws Exception {
        JsonNode items = seededList();
        assertTrue(items.size() >= 25, "seeded dataset expected");
        Set<Long> seen = new HashSet<>();
        for (JsonNode item : items) {
            long id = item.get("id").asLong();
            assertTrue(seen.add(id));
            JsonNode detail = json("/api/products/" + id);
            assertEquals(item, detail, "detail JSON must equal the list item JSON for id " + id);
            assertEquals(id, detail.get("id").asLong());
        }
    }

    @Test
    void seededProductExposesExactlyTheContractFields() throws Exception {
        long id = seededList().get(0).get("id").asLong();
        var result = mvc.perform(get("/api/products/" + id))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();
        JsonNode detail = mapper.readTree(result.getResponse().getContentAsString());

        assertEquals(Set.of("category", "description", "id", "imageUrl", "name", "price"), fieldNames(detail));
        assertTrue(detail.get("price").isNumber());
        assertFalse(detail.get("name").asText().isBlank());
        assertFalse(detail.get("description").asText().isBlank());
        assertFalse(detail.get("imageUrl").asText().isBlank());
        JsonNode category = detail.get("category");
        assertNotNull(category);
        assertEquals(Set.of("id", "name"), fieldNames(category), "category must not leak its products");
    }

    @Test
    void seededSmartPhoneDetailMatchesSeedValues() throws Exception {
        JsonNode smartPhone = null;
        for (JsonNode item : seededList()) {
            if ("Smart phone".equals(item.get("name").asText())) {
                smartPhone = item;
            }
        }
        assertNotNull(smartPhone, "seeded 'Smart phone' product expected");
        JsonNode detail = json("/api/products/" + smartPhone.get("id").asLong());
        assertEquals("Latest model samsung smart phone.", detail.get("description").asText());
        assertEquals(599.99, detail.get("price").asDouble(), 0.0001);
        assertEquals("https://placehold.co/600x400", detail.get("imageUrl").asText());
        assertEquals("Electronics", detail.get("category").get("name").asText());
    }

    @Test
    void productDetailIsReadOnly() throws Exception {
        long id = seededList().get(0).get("id").asLong();
        String url = "/api/products/" + id;
        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[]{
                post(url).contentType(MediaType.APPLICATION_JSON).content("{}"),
                put(url).contentType(MediaType.APPLICATION_JSON).content("{}"),
                patch(url).contentType(MediaType.APPLICATION_JSON).content("{}"),
                delete(url)}) {
            mvc.perform(request).andExpect(status().isMethodNotAllowed());
        }
        mvc.perform(get(url)).andExpect(status().isOk());
    }

    @Test
    void idJustBeyondSeededRangeAndLongBoundsReturn404() throws Exception {
        long maxSeeded = 0;
        for (JsonNode item : seededList()) {
            maxSeeded = Math.max(maxSeeded, item.get("id").asLong());
        }
        for (String id : new String[]{String.valueOf(maxSeeded + 1), String.valueOf(Long.MAX_VALUE), String.valueOf(Long.MIN_VALUE)}) {
            mvc.perform(get("/api/products/" + id)).andExpect(status().isNotFound());
        }
    }

    @Test
    void idsJustOutsideLongRangeReturn400() throws Exception {
        mvc.perform(get("/api/products/9223372036854775808")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products/-9223372036854775809")).andExpect(status().isBadRequest());
    }

    @Test
    void existingEndpointsUnchangedOnSeededData() throws Exception {
        JsonNode categories = json("/api/categories");
        assertTrue(categories.isArray());
        assertEquals(3, categories.size());
        long electronicsId = -1;
        for (JsonNode c : categories) {
            if ("Electronics".equals(c.get("name").asText())) {
                electronicsId = c.get("id").asLong();
            }
        }
        JsonNode byCategory = json("/api/products/category/" + electronicsId);
        assertTrue(byCategory.isArray());
        assertTrue(byCategory.size() >= 9);
        for (JsonNode p : byCategory) {
            assertEquals(electronicsId, p.get("category").get("id").asLong());
        }
        assertTrue(json("/api/products").has("items"));
    }
}
