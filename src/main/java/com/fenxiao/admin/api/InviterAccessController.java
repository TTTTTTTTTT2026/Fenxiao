package com.fenxiao.admin.api;

import com.fenxiao.common.security.DistributionAccessGuard;
import com.fenxiao.distribution.service.InviterAccessService;
import com.fenxiao.distribution.service.InviterAccessService.State;
import com.fenxiao.distribution.service.InviterAccessService.Target;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/admin/distribution/inviter-access")
public class InviterAccessController {
    private final DistributionAccessGuard access;
    private final InviterAccessService service;

    public InviterAccessController(DistributionAccessGuard access, InviterAccessService service) {
        this.access = access;
        this.service = service;
    }

    public record Change(List<Target> targets, Boolean restricted, String reason) {}

    @GetMapping("/{userId}")
    public State get(@PathVariable long userId, @RequestHeader(value="X-Admin-Session", required=false) String session) {
        return service.get(userId, access.assertAdminAccountManageAccess(null, session));
    }

    @PutMapping
    public List<State> change(@RequestBody Change request, HttpServletRequest http,
                              @RequestHeader(value="X-Admin-Session", required=false) String session) {
        return service.change(request.targets(), request.restricted(), request.reason(),
                access.assertAdminAccountManageAccess(null, session), http.getRemoteAddr());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String,String>> conflict(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason()));
    }
}
