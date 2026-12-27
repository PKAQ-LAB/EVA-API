package org.pkaq.eva.auth.session;

import org.pkaq.eva.auth.authentication.vo.LoginUserInfoVo;
import org.pkaq.eva.auth.session.model.SessionDecision;
import org.pkaq.eva.auth.session.model.SessionRecord;
import org.pkaq.eva.web.client.ClientInfo;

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
