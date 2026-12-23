package com.fenxiao.distribution.service;

import com.fenxiao.admin.entity.AdminAccount;
import com.fenxiao.admin.repository.AdminAccountRepository;
import com.fenxiao.admin.service.AdminPasswordHasher;
import com.fenxiao.admin.service.AdminSessionService;
import com.fenxiao.distribution.api.dto.IssueInviteCodeRequest;
import com.fenxiao.user.repository.UserDistributionProfileRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.concurrent.atomic.AtomicLong;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@AutoConfigureMockMvc
@SpringBootTest
class InviterAccessIntegrationTest {
    static final String URL = "/admin/distribution/inviter-access";
    static final AtomicLong IDS = new AtomicLong(93000000);
    @Autowired MockMvc mvc;
    @Autowired AdminAccountRepository admins;
    @Autowired AdminPasswordHasher passwords;
    @Autowired AdminSessionService sessions;
    @Autowired JdbcTemplate jdbc;
    @Autowired DistributionBindingService profiles;
    @Autowired InviteCodeIssueService codes;
    @Autowired UserDistributionProfileRepository users;
    @Autowired InviterAccessService policies;

    @Test void explicitBatchIsAtomicVersionedAuditedAndReversible() throws Exception {
        var root = admin("super_admin","*");
        var owner = profiles.createProfile(IDS.incrementAndGet(),"ID","id",null);
        long id = owner.getUserId();
        long child = profiles.createProfile(IDS.incrementAndGet(),"ID","id",owner.getInviteCode()).getUserId();
        var other = profiles.createProfile(IDS.incrementAndGet(),"ID","id",null);
        String both = target(id,0) + "," + target(child,0);
        change(root,both,true).andExpect(status().isOk()).andExpect(jsonPath("$[1].version").value(1));
        mvc.perform(get(URL+"/"+id).header("X-Admin-Session",root)).andExpect(status().isOk())
                .andExpect(jsonPath("$.restricted").value(true));
        assertThatThrownBy(() -> profiles.createProfile(IDS.incrementAndGet(),"ID","id",owner.getInviteCode()))
                .hasMessage("INVITER_RESTRICTED");
        assertThat(users.existsById(IDS.get())).isFalse();
        assertThatThrownBy(() -> codes.issue(new IssueInviteCodeRequest("LINKY","+628555550001",String.valueOf(id))))
                .hasMessage("INVITER_RESTRICTED");
        assertThat(profiles.createProfile(IDS.incrementAndGet(),"ID","id",other.getInviteCode())).isNotNull();
        assertThat(jdbc.queryForObject("SELECT level1_inviter_id FROM distribution_relation WHERE user_id=?",Long.class,child)).isEqualTo(id);
        change(root,target(id,1)+","+target(child,0),false).andExpect(status().isConflict());
        assertThat(policies.restricted(id)).isTrue();
        change(root,target(id,1),true).andExpect(status().isOk()).andExpect(jsonPath("$[0].version").value(1));
        change(root,target(id,1),false).andExpect(status().isOk()).andExpect(jsonPath("$[0].version").value(2));
        assertThat(policies.restricted(child)).isTrue();
        assertThat(profiles.createProfile(IDS.incrementAndGet(),"ID","id",owner.getInviteCode())).isNotNull();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM operation_audit_log WHERE module_name='INVITER_ACCESS' AND target_id=?",Integer.class,id)).isEqualTo(2);
    }

    @Test void rejectsScopedOrUnauthorizedOperatorsAndInvalidBatches() throws Exception {
        long id = profiles.createProfile(IDS.incrementAndGet(),"ID","id",null).getUserId();
        String one = target(id,0);
        change(admin("admin","*"),one,true).andExpect(status().isForbidden());
        change(admin("super_admin","ID"),one,true).andExpect(status().isForbidden());
        String root = admin("super_admin","*");
        change(root,one+","+one,true).andExpect(status().isBadRequest());
        change(root,one+","+target(999999999L,0),true).andExpect(status().isBadRequest());
        change(root,"",true).andExpect(status().isBadRequest());
        assertThat(policies.restricted(id)).isFalse();
    }

    private String admin(String role, String region) {
        String name="access_"+IDS.incrementAndGet();
        String password="Test-Only-Invoker!2026";
        var admin=AdminAccount.create(name,name,role,passwords.hash(password),true);
        admin.updateProfile(name,role,"*","*",region);
        admins.save(admin);
        return sessions.createSession(name,password,false,name,"JUnit").sessionToken();
    }

    private String target(long userId, long version) {
        return "{\"userId\":"+userId+",\"expectedVersion\":"+version+"}";
    }

    private ResultActions change(String session,String targets,boolean restricted) throws Exception {
        return mvc.perform(put(URL).header("X-Admin-Session",session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"targets\":["+targets+"],\"restricted\":"+restricted+",\"reason\":\"test\"}"));
    }
}
