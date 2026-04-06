package com.example.MSPTest;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/playwright")
public class PlaywrightController {

	private final PlaywrightService playwrightService;
    private final PlaywrightServiceSel playwrightServiceSel;

	private final ObjectMapper objectMapper = new ObjectMapper();

	public PlaywrightController(PlaywrightService playwrightService,PlaywrightServiceSel playwrightServiceSel) {
		this.playwrightService = playwrightService;
        this.playwrightServiceSel=playwrightServiceSel;
	}

    //--------------------------------
    //To execute JSONL playwright script as payload
	@PostMapping("/execute")
	public ResponseEntity<PlaywrightResponse> execute(@RequestBody Map<String, Object> request) {
		PlaywrightResponse response = playwrightService.execute(request);
		return ResponseEntity.ok(response);
	}

	@PostMapping("/execute-batch")
	public ResponseEntity<List<PlaywrightResponse>> executeBatch(@RequestBody List<Map<String, Object>> requests) {
		List<PlaywrightResponse> responses = playwrightService.executeBatch(requests);
		return ResponseEntity.ok(responses);
	}

	@PostMapping("/execute-recording")
	public ResponseEntity<List<RecordingResponse>> executeRecording(
			@RequestBody List<Map<String, Object>> actions,
			@RequestParam(required = false, defaultValue = "chromium") List<String> browserType) {
		List<RecordingResponse> responses = playwrightService.executeRecording(actions, browserType);
		return ResponseEntity.ok(responses);
	}

    //To execute JSONL playwright file uploaded
    @PostMapping("/execute-file")
    public ResponseEntity<List<RecordingResponse>> executeFile(
            @RequestParam String file,
            @RequestParam(required = false, defaultValue = "chromium") List<String> browserType)
    {
        try {
            ClassPathResource resource = new ClassPathResource(file);
            try (InputStream is = resource.getInputStream()) {
                String json = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                List<Map<String, Object>> actions = objectMapper.readValue(json,
                        new TypeReference<List<Map<String, Object>>>() {});
                List<RecordingResponse> responses = playwrightService.executeRecording(actions, browserType);
                return ResponseEntity.ok(responses);
            }
        } catch (Exception e) {
            return ResponseEntity.ok(List.of(RecordingResponse.builder()
                    .status("ERROR")
                    .message("Failed to load file: " + e.getMessage())
                    .build()));
        }
    }
    //-------------------------------------------------

    // To execute selenium file script uploaded
	@PostMapping("/execute-side")
	public ResponseEntity<List<RecordingResponse>> executeSideFile(
			@RequestParam(required = false, defaultValue = "sel.side") String file,
			@RequestParam(required = false, defaultValue = "chromium") List<String> browserType) {
		try {
			ClassPathResource resource = new ClassPathResource(file);
			try (InputStream is = resource.getInputStream()) {
				String sideJson = new String(is.readAllBytes(), StandardCharsets.UTF_8);
				List<RecordingResponse> responses = playwrightServiceSel.executeSideFile(sideJson, browserType);
				return ResponseEntity.ok(responses);
			}
		} catch (Exception e) {
			return ResponseEntity.ok(List.of(RecordingResponse.builder()
					.status("ERROR")
					.message("Failed to load .side file: " + e.getMessage())
					.build()));
		}
	}

    //-------------------------------------------
}
