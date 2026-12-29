package com.ligwen.suite.ai;

/** mode 区分本地规则或检索与外部模型回答。 */
public record Answer(String answer, String mode) {}
