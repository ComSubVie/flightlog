package com.flightlog.backend.dev;

import com.flightlog.backend.pilot.Pilot;
import com.flightlog.backend.pilot.PilotRepository;
import com.flightlog.backend.user.UserAccount;
import com.flightlog.backend.user.UserAccountRepository;
import java.util.HashMap;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class DevSeedAccountPilotImporter {
    private final UserAccountRepository userRepository;
    private final PilotRepository pilotRepository;
    private final PasswordEncoder passwordEncoder;

    public DevSeedAccountPilotImporter(UserAccountRepository userRepository, PilotRepository pilotRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.pilotRepository = pilotRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public ImportedPeople importRecords(DevSeedData data) {
        Map<String, UserAccount> users = new HashMap<>();
        for (DevSeedData.User item : data.users()) {
            UserAccount user = new UserAccount(item.username(), item.name(), item.email(),
                    passwordEncoder.encode(item.password()), item.role());
            user.setTransferKey(item.key());
            users.put(item.key(), userRepository.saveAndFlush(user));
        }

        Map<String, Pilot> pilots = new HashMap<>();
        for (DevSeedData.Pilot item : data.pilots()) {
            Pilot pilot = new Pilot(item.name(), item.description(), item.registration());
            pilot.setTransferKey(item.key());
            item.managerKeys().forEach(key -> pilot.getManagers().add(users.get(key)));
            pilots.put(item.key(), pilotRepository.saveAndFlush(pilot));
        }
        return new ImportedPeople(users, pilots);
    }

    public record ImportedPeople(Map<String, UserAccount> users, Map<String, Pilot> pilots) {
    }
}
