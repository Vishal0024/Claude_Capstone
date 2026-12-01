package org.ecom.productcatalog.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.ecom.productcatalog.Product;
import org.ecom.productcatalog.model.Category;
import org.ecom.productcatalog.repository.CategoryRepository;
import org.ecom.productcatalog.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP-level tests for GET /api/products/{id} (EPMCDMETST-75162).
 * Error assertions use status and the resolved exception: MockMvc does not dispatch to the error controller,
 * so the JSON body (including "message") is not asserted.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ProductDetailTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    private final ObjectMapper mapper = new ObjectMapper();

    private Long savedProductId;
    private Long savedCategoryId;

    @BeforeEach
    void setUp() {
        productRepository.deleteAll();
        categoryRepository.deleteAll();

        Category category = new Category();
        category.setName("Detail Test Category");
        savedCategoryId = categoryRepository.save(category).getId();

        Product product = new Product();
        product.setName("Detail Test Product");
        product.setDescription("Detail test description");
        product.setImageUrl("http://example.test/detail.png");
        product.setPrice(19.99);
        product.setCategory(category);
        savedProductId = productRepository.save(product).getId();
    }

    @Test
    void existingIdReturns200WithSingleProductObject() throws Exception {
        MvcResult result = mvc.perform(get("/api/products/" + savedProductId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(savedProductId))
                .andExpect(jsonPath("$.imageUrl").value("http://example.test/detail.png"))
                .andExpect(jsonPath("$.name").value("Detail Test Product"))
                .andExpect(jsonPath("$.description").value("Detail test description"))
                .andExpect(jsonPath("$.price").value(19.99))
                .andExpect(jsonPath("$.category.name").value("Detail Test Category"))
                .andReturn();

        JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
        assertTrue(body.isObject(), "body must be a single object, not an array");
        assertFalse(body.has("items"), "body must not be wrapped in a paged envelope");
    }

    @Test
    void unknownIdReturns404WithReason() throws Exception {
        for (String id : new String[]{"999999", "0", "-1"}) {
            MvcResult result = mvc.perform(get("/api/products/" + id))
                    .andExpect(status().isNotFound())
                    .andReturn();
            Exception resolved = result.getResolvedException();
            ResponseStatusException ex = assertInstanceOf(ResponseStatusException.class, resolved,
                    "id " + id + " must resolve to ResponseStatusException");
            assertEquals("Product not found", ex.getReason());
        }
    }

    @Test
    void nonLongIdReturns400() throws Exception {
        for (String id : new String[]{"abc", "1.5", "99999999999999999999"}) {
            mvc.perform(get("/api/products/" + id)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void categoryPathWithoutIdReturns400() throws Exception {
        mvc.perform(get("/api/products/category")).andExpect(status().isBadRequest());
    }

    @Test
    void categoryPathIsNotShadowedByIdMapping() throws Exception {
        mvc.perform(get("/api/products/category/" + savedCategoryId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[?(@.id == " + savedProductId + ")]").isNotEmpty());
    }

    @Test
    void trailingSlashIsNotRoutedToIdMapping() throws Exception {
        // Spring 6 does not match trailing slashes: /api/products/ is neither the list nor {id}.
        mvc.perform(get("/api/products/")).andExpect(status().isNotFound());
    }
}
