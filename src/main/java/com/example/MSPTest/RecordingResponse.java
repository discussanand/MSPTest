package com.example.MSPTest;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class RecordingResponse {

	private String status;
	private String message;
	private String browserType;
	private int totalSteps;
	private int passedSteps;
	private int failedSteps;
	private int totalAssertions;
	private int passedAssertions;
	private int failedAssertions;
	private String finalPageTitle;
	private String finalPageUrl;
	private List<RecordingStepResult> steps;
	private LocalDateTime startDateTime;
	private LocalDateTime endDateTime;
	private String totalTimeTaken;
}
