import { Route, Routes } from 'react-router-dom';
import { FoundationPage } from '@/pages/foundation-page';
import { HomePage } from '@/pages/home-page';
import { NotFoundPage } from '@/pages/not-found-page';
import { RequireAuth } from '@/modules/auth/auth-provider';
import { AuthPage, ForgotPasswordPage, ResetPasswordPage } from '@/modules/auth/auth-pages';
import { DashboardPage, ProfilePage } from '@/modules/auth/account-pages';
import { AdminAccountsPage } from '@/modules/auth/admin-accounts-page';
import { AnimalDirectoryPage, AnimalDetailPage, AnimalRegisterPage, AnimalWorkspacePage } from '@/modules/zoo/animal-pages';
import { StaffPage } from '@/modules/zoo/staff-page';
import { ResourcePage } from '@/modules/shared/resource-page';
import { catalog } from '@/modules/zoo/catalog-config';
import { careConfigs } from '@/modules/care/care-config';
import { InventoryStockPage } from '@/modules/care/inventory-page';
import { FeedingPage } from '@/modules/care/feeding-page';
import { ClinicalRecordPage, MedicationTasksPage, TreatmentPage, VeterinaryVisitsPage } from '@/modules/care/clinical-pages';
import { BookingDetailPage, BookingHistoryPage, GateVerificationPage, TicketBookingPage } from '@/modules/visitor/booking-pages';
import { EventAttendeesPage, EventDetailPage, EventRegistrationsPage, EventsPage } from '@/modules/visitor/event-pages';
import { admissionConfigs } from '@/modules/visitor/admission-config';
import { ZooMapPage, mapPathConfig } from '@/modules/map/map-page';
import { MapLandmarksPage } from '@/modules/map/map-editor';
import { AnnouncementManagementPage, NotificationsPage } from '@/modules/notifications/notification-pages';
import { SosPage, SosDetailPage } from '@/modules/safety/sos-pages';
import { FeedbackPage } from '@/modules/safety/feedback-page';
import { ReportsPage } from '@/modules/reporting/reports-page';
import { AuditPage } from '@/modules/reporting/audit-page';
import { maintenanceConfig } from '@/modules/zoo/maintenance-config';
import { CertificationsPage } from '@/modules/zoo/certification-page';
import { DeliveryJobsPage } from '@/modules/reporting/delivery-page';
import { PublicAnnouncementsPage } from '@/pages/announcements-page';
import { SpeciesPage } from '@/modules/zoo/reference-collection';
import { FavouritesPage, AnimalLeaderboardPage, BirthdaysPage, QrGalleryPage, OriginMapPage, HabitatVideosPage } from '@/modules/visitor/discovery-pages';
import { MyAdoptionsPage, AdoptionCertificatePage, ManageAdoptionsPage } from '@/modules/visitor/adoption-pages';
import { AssistantPage } from '@/modules/assistant/assistant-page';
import { KnowledgePage } from '@/modules/assistant/knowledge-page';
import { IdentificationPage } from '@/modules/identification/identification-page';

export function AppRoutes() {
  return <Routes><Route path="/" element={<HomePage />} /><Route path="/system" element={<FoundationPage />} />
    <Route path="/tickets" element={<TicketBookingPage />} /><Route path="/events" element={<EventsPage />} /><Route path="/events/:id" element={<EventDetailPage />} />
    <Route path="/map" element={<ZooMapPage />} />
    <Route path="/announcements" element={<PublicAnnouncementsPage />} />
    <Route path="/explore/rankings" element={<AnimalLeaderboardPage />} /><Route path="/explore/birthdays" element={<BirthdaysPage />} />
    <Route path="/explore/qr" element={<QrGalleryPage />} /><Route path="/explore/origins" element={<OriginMapPage />} /><Route path="/explore/videos" element={<HabitatVideosPage />} />
    <Route element={<RequireAuth anyRoles={['VISITOR', 'ADMIN']} />}><Route path="/assistant" element={<AssistantPage />} /></Route>
    <Route element={<RequireAuth anyRoles={['VISITOR', 'ADMIN']} />}><Route path="/identify" element={<IdentificationPage />} /></Route>
    <Route element={<RequireAuth role="ADMIN" permission="educational.write" />}><Route path="/admin/assistant" element={<KnowledgePage />} /></Route>
    <Route element={<RequireAuth role="VISITOR" />}><Route path="/visitor/favourites" element={<FavouritesPage />} /><Route path="/visitor/adoptions" element={<MyAdoptionsPage />} /><Route path="/visitor/adoptions/:id/certificate" element={<AdoptionCertificatePage />} /></Route>
    <Route element={<RequireAuth role="ADMIN" permission="adoption.manage" />}><Route path="/admin/adoptions" element={<ManageAdoptionsPage />} /></Route>
    <Route element={<RequireAuth role="ADMIN" permission="document.sync.retry" />}><Route path="/workspace/delivery" element={<DeliveryJobsPage />} /></Route>
    <Route element={<RequireAuth />}><Route path="/sos" element={<SosPage />} /><Route path="/sos/:id" element={<SosDetailPage />} /></Route>
    <Route element={<RequireAuth anyRoles={['ADMIN','VISITOR']} />}><Route path="/feedback" element={<FeedbackPage />} /></Route>
    <Route element={<RequireAuth permission="reports.read" anyRoles={['ADMIN','STAFF']} />}><Route path="/reports" element={<ReportsPage />} /></Route>
    <Route element={<RequireAuth role="ADMIN" permission="audit.read" />}><Route path="/audit" element={<AuditPage />} /></Route>
    <Route element={<RequireAuth permission="maintenance.write" anyRoles={['ADMIN','STAFF']} />}><Route path="/workspace/maintenance" element={<ResourcePage config={maintenanceConfig} />} /></Route>
    <Route element={<RequireAuth anyRoles={['ADMIN','STAFF']} />}><Route path="/workspace/certifications" element={<CertificationsPage />} /></Route>
    <Route element={<RequireAuth />}><Route path="/notifications" element={<NotificationsPage />} /></Route>
    <Route element={<RequireAuth anyPermissions={['announcement.publish','emergency.publish']} anyRoles={['ADMIN','STAFF']} />}><Route path="/workspace/announcements" element={<AnnouncementManagementPage />} /></Route>
    <Route element={<RequireAuth role="ADMIN" permission="map.manage" />}><Route path="/workspace/map-paths" element={<ResourcePage config={mapPathConfig} />} /></Route>
    <Route element={<RequireAuth />}><Route path="/bookings" element={<BookingHistoryPage />} /><Route path="/bookings/:id" element={<BookingDetailPage />} /></Route>
    <Route element={<RequireAuth role="VISITOR" />}><Route path="/my-events" element={<EventRegistrationsPage />} /></Route>
    <Route element={<RequireAuth permission="ticket.verify" />}><Route path="/workspace/gate" element={<GateVerificationPage />} /></Route>
    <Route element={<RequireAuth role="ADMIN" permission="ticket.configure" />}><Route path="/workspace/ticket-categories" element={<ResourcePage config={admissionConfigs.categories} />} /><Route path="/workspace/visit-days" element={<ResourcePage config={admissionConfigs.days} />} /></Route>
    <Route element={<RequireAuth permission="event.manage" />}><Route path="/workspace/events" element={<ResourcePage config={admissionConfigs.events} />} /><Route path="/workspace/events/:id" element={<EventAttendeesPage />} /></Route>
    <Route path="/animals" element={<AnimalDirectoryPage />} /><Route path="/animals/:id" element={<AnimalDetailPage />} />
    <Route element={<RequireAuth permission="inventory.read" />}><Route path="/workspace/inventory" element={<ResourcePage config={careConfigs.inventory} />} /><Route path="/workspace/stock" element={<InventoryStockPage />} /><Route path="/workspace/stock/:id" element={<InventoryStockPage />} /></Route>
    <Route element={<RequireAuth permission="health.read" />}><Route path="/workspace/health" element={<ResourcePage config={careConfigs.health} />} /><Route path="/workspace/health/:id" element={<ClinicalRecordPage />} /><Route path="/workspace/visits" element={<VeterinaryVisitsPage />} /><Route path="/workspace/treatments" element={<ResourcePage config={careConfigs.treatments} />} /><Route path="/workspace/treatments/:id" element={<TreatmentPage />} /></Route>
    <Route element={<RequireAuth permission="medication.administer" />}><Route path="/workspace/medication" element={<MedicationTasksPage />} /></Route>
    <Route element={<RequireAuth anyPermissions={['feeding.write','feeding.complete']} />}><Route path="/workspace/feeding" element={<FeedingPage />} /></Route>
    <Route element={<RequireAuth permission="animal.read" />}><Route path="/workspace/animals" element={<AnimalRegisterPage />} /><Route path="/workspace/animals/:id" element={<AnimalWorkspacePage />} /></Route>
    <Route element={<RequireAuth role="ADMIN" />}><Route path="/workspace/species" element={<SpeciesPage />} /><Route path="/workspace/enclosures" element={<ResourcePage config={catalog.enclosures} />} /><Route path="/workspace/landmarks" element={<MapLandmarksPage />} /></Route>
    <Route element={<RequireAuth anyRoles={['ADMIN','STAFF']} />}><Route path="/workspace/staff" element={<StaffPage />} /></Route>
    <Route path="/login" element={<AuthPage mode="login" />} /><Route path="/register" element={<AuthPage mode="register" />} />
    <Route path="/forgot-password" element={<ForgotPasswordPage />} /><Route path="/reset-password" element={<ResetPasswordPage />} /><Route path="/activate-staff" element={<ResetPasswordPage activation />} />
    <Route element={<RequireAuth />}><Route path="/profile" element={<ProfilePage />} /></Route>
    <Route element={<RequireAuth role="ADMIN" />}><Route path="/admin" element={<DashboardPage role="admin" />} /></Route>
    <Route element={<RequireAuth role="ADMIN" permission="user.manage" />}><Route path="/admin/accounts" element={<AdminAccountsPage />} /></Route>
    <Route element={<RequireAuth role="STAFF" />}><Route path="/staff" element={<DashboardPage role="staff" />} /></Route>
    <Route element={<RequireAuth role="VISITOR" />}><Route path="/visitor" element={<DashboardPage role="visitor" />} /></Route>
    <Route path="*" element={<NotFoundPage />} /></Routes>;
}
