package com.yasser.footballersmarket.fixture;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

// a club appearing in a discovered fixture. only teams referenced by a saved fixture are stored.
// discovery keeps name and logo current on the existing row (rename), never by saving a new object
// over it: that would wipe badgeUrl, which discovery does not know
@Entity
@Table(name = "team")
public class Team {
    // rapid api team id, assigned from the fixtures response (no generation)
    @Id
    private Long id;
    private String name;
    private String logoUrl;
    // the club's 365scores badge, what a fixture-maintained player shows (logoUrl is api-football's,
    // whose image host errors on bulk loads). filled once from the badge most of its players carried,
    // then by the first player created at a club without one. null: none known yet
    private String badgeUrl;

    public Team() {}

    public Team(Long id, String name, String logoUrl) {
        this.id = id;
        this.name = name;
        this.logoUrl = logoUrl;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getLogoUrl() {
        return logoUrl;
    }

    public String getBadgeUrl() {
        return badgeUrl;
    }

    public void setBadgeUrl(String badgeUrl) {
        this.badgeUrl = badgeUrl;
    }

    // what a fixture discovery reports for it now; the badge is not discovery's and stays
    public void rename(String name, String logoUrl) {
        this.name = name;
        this.logoUrl = logoUrl;
    }
}
