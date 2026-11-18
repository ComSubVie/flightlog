package com.flightlog.backend.datatransfer;

import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccountRepository;
import org.springframework.stereotype.Component;

@Component
public class LegacyPeopleRepositories {
    private final UserAccountRepository users;
    private final PilotRepository pilots;

    public LegacyPeopleRepositories(UserAccountRepository users, PilotRepository pilots) {
        this.users = users;
        this.pilots = pilots;
    }

    public UserAccountRepository users() {
        return users;
    }

    public PilotRepository pilots() {
        return pilots;
    }
}
