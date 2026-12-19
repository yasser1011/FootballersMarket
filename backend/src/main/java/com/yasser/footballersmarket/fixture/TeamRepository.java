package com.yasser.footballersmarket.fixture;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface TeamRepository extends JpaRepository<Team, Long> {

    // a club known from elsewhere than a fixture (the season seed's rapid stats): a row for it if it
    // has none. an existing row is left exactly as it is -- discovery owns its name and logo, and
    // its badge must survive
    @Modifying
    @Query(nativeQuery = true, value = "insert into team (id, name, logo_url) values (:id, :name, :logoUrl) "
            + "on conflict (id) do nothing")
    void insertIfMissing(@Param("id") Long id, @Param("name") String name, @Param("logoUrl") String logoUrl);
}
