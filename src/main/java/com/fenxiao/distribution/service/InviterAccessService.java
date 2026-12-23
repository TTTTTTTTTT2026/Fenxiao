package com.fenxiao.distribution.service;

import com.fenxiao.admin.service.AdminSessionService.AdminPrincipal;
import com.fenxiao.audit.entity.OperationAuditLog;
import com.fenxiao.audit.repository.OperationAuditLogRepository;
import com.fenxiao.common.api.ForbiddenException;
import com.fenxiao.user.repository.UserDistributionProfileRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/** Controls new invitations, assisted submissions and pre-registration, never earnings or self-service. */
@Service
@Transactional(readOnly = true)
public class InviterAccessService {
    private final JdbcTemplate jdbc;
    private final UserDistributionProfileRepository users;
    private final OperationAuditLogRepository audits;
    private final Clock clock;

    public InviterAccessService(JdbcTemplate jdbc, UserDistributionProfileRepository users,
                                OperationAuditLogRepository audits, Clock clock) {
        this.jdbc = jdbc;
        this.users = users;
        this.audits = audits;
        this.clock = clock;
    }

    public record State(long userId, boolean restricted, long version) {}
    public record Target(Long userId, Long expectedVersion) {}

    public boolean restricted(long userId) {
        return state(userId, false).restricted();
    }

    // Read the latest policy under the same profile lock as administrative changes.
    // A plain snapshot read here could accept an old code after a concurrent restriction.
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireAllowed(long userId) {
        if (lockedState(userId).restricted()) throw new ForbiddenException("INVITER_RESTRICTED");
    }

    private State lockedState(long userId) {
        users.findByIdForBinding(userId).orElseThrow(() -> new IllegalArgumentException("user not found"));
        return state(userId, true);
    }

    private State state(long userId, boolean lock) {
        String query = "SELECT restricted, version_no FROM inviter_restriction WHERE user_id=?";
        return jdbc.query(lock ? query + " FOR UPDATE" : query,
                (rs, n) -> new State(userId, rs.getBoolean(1), rs.getLong(2)), userId)
                .stream().findFirst().orElse(new State(userId, false, 0));
    }

    public State get(long userId, AdminPrincipal actor) {
        authorize(actor);
        if (!users.existsById(userId)) throw new IllegalArgumentException("user not found");
        return state(userId, false);
    }

    @Transactional
    public List<State> change(List<Target> targets, Boolean restricted, String reason, AdminPrincipal actor, String ip) {
        authorize(actor);
        if (restricted == null || reason == null || reason.isBlank() || reason.length() > 255
                || targets == null || targets.isEmpty() || targets.size() > 200)
            throw new IllegalArgumentException("expected 1-200 targets, a restriction state and a reason");
        var versions = new TreeMap<Long, Long>();
        for (Target t : targets) {
            if (t == null || t.userId() == null || t.userId() <= 0 || t.expectedVersion() == null
                    || t.expectedVersion() < 0 || versions.put(t.userId(), t.expectedVersion()) != null)
                throw new IllegalArgumentException("invalid or duplicate inviter target");
        }

        var result = new ArrayList<State>();
        LocalDateTime now = LocalDateTime.now(clock);
        for (var entry : versions.entrySet()) {
            long id = entry.getKey();
            State before = lockedState(id);
            if (before.version() != entry.getValue())
                throw new ResponseStatusException(HttpStatus.CONFLICT, "邀请权限已变化，请重新核对名单和版本");
            if (before.restricted() == restricted) {
                result.add(before);
                continue;
            }
            State after = new State(id, restricted, before.version() + 1);
            int count = before.version() == 0
                    ? jdbc.update("INSERT INTO inviter_restriction(user_id,restricted,version_no,updated_by,updated_at) VALUES(?,?,?,?,?)",
                            id, restricted, after.version(), actor.accountId(), now)
                    : jdbc.update("UPDATE inviter_restriction SET restricted=?,version_no=?,updated_by=?,updated_at=? WHERE user_id=? AND version_no=?",
                            restricted, after.version(), actor.accountId(), now, id, before.version());
            if (count != 1) throw new IllegalStateException("inviter policy update failed");
            audits.save(OperationAuditLog.create(actor.accountId(), actor.role(), "INVITER_ACCESS", "USER", id,
                    restricted ? "RESTRICT" : "RESTORE", before.toString(), after.toString(), ip, reason.strip(), now));
            result.add(after);
        }
        return result;
    }

    private static void authorize(AdminPrincipal actor) {
        if (!"super_admin".equalsIgnoreCase(actor.role()) || !global(actor.regionScope())
                || !global(actor.guildScope()) || !global(actor.platformScope()))
            throw new ForbiddenException("仅全局最高管理员可管理邀请权限");
    }

    private static boolean global(String scope) {
        return scope == null || scope.isBlank() || "*".equals(scope.trim());
    }
}
