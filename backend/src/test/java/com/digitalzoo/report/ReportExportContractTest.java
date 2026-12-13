package com.digitalzoo.report;

import com.digitalzoo.audit.AuditService;
import com.digitalzoo.common.ApiErrors;
import com.digitalzoo.security.CurrentUser;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** MVC content negotiation only; no application server, database, credentials or security changes. */
class ReportExportContractTest {
    @Test void csvExportRejectsJsonOnlyAcceptBeforeQueryingAnyReport() throws Exception {
        var service=mock(ReportService.class);
        var audit=mock(AuditService.class);
        var mvc=MockMvcBuilders.standaloneSetup(new ReportController(service,audit)).setControllerAdvice(new ApiErrors()).build();
        var result=mvc.perform(get("/api/v1/reports/feeding/export").param("from","2026-11-12").param("to","2026-11-13")
                .accept(MediaType.APPLICATION_JSON)).andReturn();
        assertThat(result.getResolvedException()).isInstanceOf(org.springframework.web.HttpMediaTypeNotAcceptableException.class);
        assertThat(result.getResponse().getStatus()).isGreaterThanOrEqualTo(400);
        verifyNoInteractions(service,audit);
    }
    @Test void csvAcceptReturnsTheActualCsvContractAndRecordsTheExistingAuditAction() throws Exception {
        var service=mock(ReportService.class); var audit=mock(AuditService.class);
        var actor=new CurrentUser("report-test-admin","report@example.test","Report Fixture",Set.of("ADMIN"),Set.of("reports.read"));
        var from=LocalDate.of(2026,11,12);var to=LocalDate.of(2026,11,13);
        when(service.csv("feeding",from,to,actor)).thenReturn("\ufeffanimalName,status\r\nJumbo,COMPLETED\r\n");
        var mvc=MockMvcBuilders.standaloneSetup(new ReportController(service,audit)).setControllerAdvice(new ApiErrors())
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(actor,null,"ROLE_ADMIN"));
        try {
            mvc.perform(get("/api/v1/reports/feeding/export").param("from",from.toString()).param("to",to.toString())
                    .header("Accept","text/csv, application/problem+json"))
                    .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/csv"))
                    .andExpect(content().string("\ufeffanimalName,status\r\nJumbo,COMPLETED\r\n"))
                    .andExpect(header().string("Content-Disposition",org.hamcrest.Matchers.containsString(".csv")));
            verify(audit).record(actor.id(),"REPORT_EXPORTED","REPORT","REPORT",null);
        } finally { SecurityContextHolder.clearContext(); }
    }
}
