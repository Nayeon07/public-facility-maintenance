package com.team03.inspection;

import java.util.Optional;

public record ReviewOutcome(String reviewId, Optional<String> followUpTaskId) {}
