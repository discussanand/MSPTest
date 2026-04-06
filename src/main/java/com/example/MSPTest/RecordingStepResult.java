package com.example.MSPTest;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class RecordingStepResult {

	private int step;
	private String action;
	private String status;
	private String browserType;
	private String message;
	private String selector;
	private String detail;
	private String pageTitle;
	private String pageUrl;
	private String expected;
	private String actual;
	private LocalDateTime startDateTime;
	private LocalDateTime endDateTime;
	private String totalTimeTaken;
}
