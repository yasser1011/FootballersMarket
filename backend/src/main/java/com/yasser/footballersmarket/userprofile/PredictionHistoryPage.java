package com.yasser.footballersmarket.userprofile;

import java.util.List;

// one page of a user's settled picks, newest match first. hasNext: whether another page follows
// (no total count: the history only ever asks for the next page)
public record PredictionHistoryPage(List<PredictionHistoryEntry> items, int page, boolean hasNext) {}
