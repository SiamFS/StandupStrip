package com.siamcode.backend.service.ai;

/**
 * A generated summary and the model that wrote it. {@link #TEMPLATE_MODEL} marks the
 * built-in template used when no AI model could produce one.
 */
public record AiSummary(String text, String model) {

    public static final String TEMPLATE_MODEL = "template";

    public static AiSummary template(String text) {
        return new AiSummary(text, TEMPLATE_MODEL);
    }

    public boolean isAi() {
        return !TEMPLATE_MODEL.equals(model);
    }
}
