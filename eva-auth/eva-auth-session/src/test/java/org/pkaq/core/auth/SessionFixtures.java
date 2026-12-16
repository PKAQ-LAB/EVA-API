package org.pkaq.core.auth;

import org.pkaq.core.auth.authentication.vo.LoginUserInfoVo;
import org.pkaq.core.auth.session.SessionDecision;
import org.pkaq.core.auth.session.SessionRecord;
import org.pkaq.web.core.client.ClientInfo;

/** 合成的已认证会话元数据。 */
public final class SessionFixtures {
    private SessionFixtures() { }

    public static SessionDecision read(String account, long tenant, long userId, long permVer) {
        var user = new LoginUserInfoVo();
        user.setId(userId);
        user.setAccount(account);
        var client = new ClientInfo(null, null, "web", null, null, null, null, null, null, null);
        return new SessionDecision("read", new SessionRecord("public-id", tenant, userId, permVer, 0L,
                new SessionRecord.Profile(user, client), 100, 200, 220, 300, 500, 250, 1), null);
    }
}
