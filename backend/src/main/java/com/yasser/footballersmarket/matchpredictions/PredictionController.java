package com.yasser.footballersmarket.matchpredictions;

import com.yasser.footballersmarket.matchpredictions.dto.ClubFixtureResponse;
import com.yasser.footballersmarket.matchpredictions.dto.MatchPredictionResponse;
import com.yasser.footballersmarket.matchpredictions.dto.PredictionHistoryItem;
import com.yasser.footballersmarket.matchpredictions.dto.PredictionReqDto;
import com.yasser.footballersmarket.user.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import javax.persistence.EntityNotFoundException;
import java.util.List;

// club match predictions, shaped like the world cup ones (WorldCupPredictionController). the fixture
// list and a user's history are public; making and reading your own picks needs a login
@RestController
public class PredictionController {
    private final PredictionService predictionService;
    private final PredictionQueryService queryService;
    private final Logger logger = LoggerFactory.getLogger(PredictionController.class);

    public PredictionController(PredictionService predictionService, PredictionQueryService queryService) {
        this.predictionService = predictionService;
        this.queryService = queryService;
    }

    @GetMapping("/api/fixtures/upcoming")
    public List<ClubFixtureResponse> upcomingFixtures() {
        return queryService.fixtures();
    }

    // create or update the caller's pick; rejected once the fixture has kicked off
    @PostMapping("/api/predictions")
    public ResponseEntity<?> predict(@AuthenticationPrincipal User user, @RequestBody PredictionReqDto req) {
        if (req == null || req.fixtureId() == null) {
            return ResponseEntity.badRequest().body("fixtureId is required");
        }
        try {
            predictionService.savePrediction(user.getId(), req);
            return ResponseEntity.ok().build();
        } catch (PredictionClosedException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (EntityNotFoundException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(e.getMessage());
        } catch (Exception e) {
            logger.error("prediction save error user {} fixture {}: {}", user.getId(), req.fixtureId(), e.getMessage());
            return ResponseEntity.internalServerError().body("error occurred");
        }
    }

    @GetMapping("/api/predictions/mine")
    public List<MatchPredictionResponse> myPredictions(@AuthenticationPrincipal User user) {
        return queryService.userPredictions(user.getId());
    }

    @GetMapping("/api/predictions/user/{userId}")
    public List<PredictionHistoryItem> userHistory(@PathVariable Long userId) {
        return queryService.userHistory(userId);
    }
}
