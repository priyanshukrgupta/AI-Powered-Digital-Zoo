package com.digitalzoo.security;

import jakarta.servlet.http.*;
import java.util.function.Supplier;
import org.springframework.security.web.csrf.*;
import org.springframework.util.StringUtils;

/** Spring Security SPA pattern: masked form attributes, raw cookie value in the JS header. */
public class SpaCsrfHandler implements CsrfTokenRequestHandler {
    private final CsrfTokenRequestHandler plain=new CsrfTokenRequestAttributeHandler();
    private final CsrfTokenRequestHandler masked=new XorCsrfTokenRequestAttributeHandler();
    @Override public void handle(HttpServletRequest request,HttpServletResponse response,Supplier<CsrfToken> token) {
        masked.handle(request,response,token); token.get();
    }
    @Override public String resolveCsrfTokenValue(HttpServletRequest request,CsrfToken token) {
        return (StringUtils.hasText(request.getHeader(token.getHeaderName()))?plain:masked).resolveCsrfTokenValue(request,token);
    }
}
