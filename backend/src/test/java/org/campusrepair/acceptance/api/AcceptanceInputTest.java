package org.campusrepair.acceptance.api;

import java.util.List;
import org.campusrepair.acceptance.AcceptanceService;
import org.campusrepair.common.api.ApiExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 不依赖测试库。即使没有 REPAIR_TEST_JDBC_URL，仍要防止 JSON 类型转换造成误验收。
class AcceptanceInputTest {
    private final AcceptanceService service = mock(AcceptanceService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AcceptanceController(service))
        .setControllerAdvice(new ApiExceptionHandler()).build();

    private void reject(String path, List<String> bodies) throws Exception {
        for (String body : bodies) {
            mvc.perform(post("/api/v1/work-orders/TEST-1" + path).contentType("application/json").content(body))
                .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(service);
    }

    @Test
    void acceptanceRejectsOrdinalOutcomesAndInvalidReasons() throws Exception {
        reject("/rounds/1/acceptance", List.of(
            "{\"expectedVersion\":3,\"outcome\":0}",
            "{\"expectedVersion\":3,\"outcome\":\"0\"}",
            "{\"expectedVersion\":3,\"outcome\":1,\"reason\":\"仍漏水\"}",
            "{\"expectedVersion\":3.9,\"outcome\":\"FIXED\"}",
            "{\"expectedVersion\":3,\"outcome\":\"NOT_FIXED\",\"reason\":123}",
            "{\"expectedVersion\":3,\"outcome\":\"NOT_FIXED\",\"reason\":\"漏\\u0000水\"}",
            "{\"expectedVersion\":3,\"outcome\":\"NOT_FIXED\",\"reason\":\"　\"}",
            "{\"expectedVersion\":3,\"outcome\":\"FIXED\",\"reason\":\"多余原因\"}"));
    }

    @Test
    void ratingRejectsCoercionAndInvalidComments() throws Exception {
        reject("/rating", List.of(
            "{\"expectedVersion\":\"4\",\"score\":1}",
            "{\"expectedVersion\":4,\"score\":4.5}",
            "{\"expectedVersion\":4,\"score\":\"5\"}",
            "{\"expectedVersion\":4,\"score\":1,\"comment\":true}",
            "{\"expectedVersion\":4,\"score\":1,\"comment\":\"评价\\u0000\"}",
            "{\"expectedVersion\":4,\"score\":1,\"comment\":\"　\"}"));
    }
}
