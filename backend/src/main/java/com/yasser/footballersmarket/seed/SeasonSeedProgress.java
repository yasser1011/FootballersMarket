package com.yasser.footballersmarket.seed;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import java.time.Instant;

// how far the season seed got with one league, so a run that stops (quota, rapid or 365 down) picks
// up where it left off the next day. one row per league, all created together when the season's
// seed starts (that same transaction zeroes everyone's stats -- so rows for this season existing
// means the zeroing is done)
@Entity
@Table(name = "season_seed_progress")
public class SeasonSeedProgress {
    // api-football league id
    @Id
    private Long leagueId;
    // rapid's season the rows belong to: rows of an older season mean a new seed starts
    private Integer season;
    // the last page written; 0 before the first
    private Integer lastPage;
    // paging.total from rapid's latest page
    private Integer totalPages;
    private Instant completedAt;

    public SeasonSeedProgress() {}

    public SeasonSeedProgress(Long leagueId, Integer season) {
        this.leagueId = leagueId;
        this.season = season;
        this.lastPage = 0;
    }

    // a new season's seed reuses the league's row
    public void restart(Integer season) {
        this.season = season;
        this.lastPage = 0;
        this.totalPages = null;
        this.completedAt = null;
    }

    public void pageWritten(int page, int totalPages) {
        this.lastPage = page;
        this.totalPages = totalPages;
    }

    public void complete(Instant at) {
        this.completedAt = at;
    }

    public boolean isComplete() {
        return completedAt != null;
    }

    public Long getLeagueId() {
        return leagueId;
    }

    public Integer getSeason() {
        return season;
    }

    public Integer getLastPage() {
        return lastPage;
    }

    public Integer getTotalPages() {
        return totalPages;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
