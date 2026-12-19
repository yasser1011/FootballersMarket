package com.yasser.footballersmarket.userprofile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// a user as anyone sees him from the rankings: public, like the rankings themselves
@RestController
@RequestMapping("/api/users/{userId}")
public class UserProfileController {
    private final UserProfileService userProfileService;
    private final Logger logger = LoggerFactory.getLogger(UserProfileController.class);

    public UserProfileController(UserProfileService userProfileService) {
        this.userProfileService = userProfileService;
    }

    // his settled picks, club and world cup together, newest match first, a page at a time
    @GetMapping("/prediction-history")
    public PredictionHistoryPage predictionHistory(@PathVariable Long userId,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "" + UserProfileService.DEFAULT_PAGE_SIZE) int size) {
        logger.info("prediction history: user {} page {} size {}", userId, page, size);
        return userProfileService.predictionHistory(userId, page, size);
    }

    // his squad: each player's price now and the owner's profit or loss on him
    @GetMapping("/squad")
    public List<UserSquadPlayer> squad(@PathVariable Long userId) {
        logger.info("squad of user {}", userId);
        return userProfileService.squad(userId);
    }
}
