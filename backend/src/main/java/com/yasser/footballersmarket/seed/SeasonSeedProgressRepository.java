package com.yasser.footballersmarket.seed;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SeasonSeedProgressRepository extends JpaRepository<SeasonSeedProgress, Long> {

    boolean existsBySeason(Integer season);
}
