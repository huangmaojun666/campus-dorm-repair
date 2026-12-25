package org.campusrepair.acceptance.api;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import org.campusrepair.acceptance.domain.AcceptanceOutcome;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public final class AcceptanceDtos {

    private AcceptanceDtos() {
    }

    // PostgreSQL text 不支持 U+0000。允许多行，但不能全是空白。
    private static final String TEXT = "(?sU)(?=.*\\S)[^\\x00]*";

    static final class StrictText extends ValueDeserializer<String> {
        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "Expected text");
            }
            return parser.getString();
        }
    }

    // 只接受契约中的名称，不能让 0 或 "0" 按枚举下标转成确认修好。
    static final class StrictOutcome extends ValueDeserializer<AcceptanceOutcome> {
        @Override
        public AcceptanceOutcome deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.hasToken(JsonToken.VALUE_STRING)) {
                for (AcceptanceOutcome outcome : AcceptanceOutcome.values()) {
                    if (outcome.name().equals(parser.getString())) {
                        return outcome;
                    }
                }
            }
            return context.reportInputMismatch(AcceptanceOutcome.class, "Expected FIXED or NOT_FIXED");
        }
    }

    // 禁止先截断小数再做范围检查，例如把 4.5 星当作 4 星，或把 3.9 当作工单版本 3。
    static final class StrictInteger extends ValueDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Integer.class, "Expected an integer");
            }
            return parser.getIntValue();
        }
    }

    public record AcceptanceRequest(
        @JsonDeserialize(using = StrictInteger.class)
        @NotNull @PositiveOrZero Integer expectedVersion,
        @JsonDeserialize(using = StrictOutcome.class)
        @NotNull AcceptanceOutcome outcome,
        @JsonDeserialize(using = StrictText.class)
        @Pattern(regexp = TEXT, message = "请填写有效的返修原因") @Size(max = 1000) String reason
    ) {

        @JsonIgnore
        @AssertTrue(message = "未修好时必须填写返修原因，确认修好时请勿填写原因")
        public boolean isOutcomeReasonValid() {
            return outcome == null || (outcome == AcceptanceOutcome.NOT_FIXED ? reason != null : reason == null);
        }
    }

    public record CreateRatingRequest(
        @JsonDeserialize(using = StrictInteger.class)
        @NotNull @PositiveOrZero Integer expectedVersion,
        @JsonDeserialize(using = StrictInteger.class)
        @NotNull @Min(value = 1, message = "评分应为 1–5 星") @Max(value = 5, message = "评分应为 1–5 星") Integer score,
        @JsonDeserialize(using = StrictText.class)
        @Pattern(regexp = TEXT, message = "请填写有效的评价意见或留空不传") @Size(max = 1000) String comment
    ) {
    }

    public record RatingResponse(
        String orderNo,
        Integer score,
        String comment,
        OffsetDateTime submittedAt
    ) {
    }
}
