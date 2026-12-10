// Livestock Management Dashboard - role-based UI (ADMIN / USER / BUYER)

let currentPage = 0;
const pageSize = 50;
let currentUser = null;
let cachedAnimals = [];
let cachedSoldAnimals = [];
let cachedDeadAnimals = [];
let cachedMarketplace = [];
let cachedPurchaseRequests = [];
let cachedMyPurchases = [];
let currentView = 'dashboard';
let pendingBuyId = null;
let cachedNotifications = [];
let currentDetailAnimal = null;
let pendingHealthRecordAnimalId = null;

const ROLE_LABELS = { ADMIN: 'Administrator', USER: 'User', BUYER: 'Buyer' };
const SPECIES_COLORS = ['#2f6bff', '#2fbf71', '#845ef7', '#ff922b', '#15aabf', '#f0524f', '#e64980'];

document.addEventListener('DOMContentLoaded', async function () {
    setupEventListeners();
    await initializeAuth();
    checkSaveSuccess();
});

function setupEventListeners() {
    document.getElementById('logout-btn').addEventListener('click', logout);
    document.getElementById('sidebar-toggle').addEventListener('click', toggleSidebar);
    document.getElementById('sidebar-backdrop').addEventListener('click', closeSidebar);

    document.querySelectorAll('.nav-link-item').forEach(item => {
        item.addEventListener('click', () => switchView(item.dataset.view));
    });
    document.querySelectorAll('[data-goto-view]').forEach(item => {
        item.addEventListener('click', () => switchView(item.dataset.gotoView));
    });
    document.getElementById('archived-refresh')?.addEventListener('click', loadArchivedAnimals);

    const searchInput = document.getElementById('search-input');
    const healthFilter = document.getElementById('health-filter');
    const genderFilter = document.getElementById('gender-filter');
    const statusFilter = document.getElementById('status-filter');
    const speciesFilter = document.getElementById('species-filter');
    const breedFilter = document.getElementById('breed-filter');
    if (searchInput) {
        searchInput.addEventListener('input', debounce(() => { currentPage = 0; loadLivestock(); }, 400));
    }
    [healthFilter, genderFilter, statusFilter, speciesFilter].forEach(filter => {
        if (filter) filter.addEventListener('change', () => { currentPage = 0; loadLivestock(); });
    });
    if (breedFilter) breedFilter.addEventListener('input', debounce(() => { currentPage = 0; loadLivestock(); }, 400));

    const marketplaceSearch = document.getElementById('marketplace-search');
    const marketplaceSpecies = document.getElementById('marketplace-species');
    const marketplaceGender = document.getElementById('marketplace-gender');
    const marketplaceMaxPrice = document.getElementById('marketplace-max-price');
    const marketplaceSort = document.getElementById('marketplace-sort');
    if (marketplaceSearch) marketplaceSearch.addEventListener('input', debounce(renderMarketplace, 300));
    if (marketplaceSpecies) marketplaceSpecies.addEventListener('change', renderMarketplace);
    if (marketplaceGender) marketplaceGender.addEventListener('change', renderMarketplace);
    if (marketplaceMaxPrice) marketplaceMaxPrice.addEventListener('input', debounce(renderMarketplace, 300));
    if (marketplaceSort) marketplaceSort.addEventListener('change', renderMarketplace);

    const qaRefresh = document.getElementById('qa-refresh');
    if (qaRefresh) qaRefresh.addEventListener('click', () => loadLivestock().then(renderDashboard));
    const animalsRefresh = document.getElementById('animals-refresh');
    if (animalsRefresh) animalsRefresh.addEventListener('click', loadLivestock);
    const marketplaceRefresh = document.getElementById('marketplace-refresh');
    if (marketplaceRefresh) marketplaceRefresh.addEventListener('click', loadMarketplace);
    const salesRefresh = document.getElementById('sales-refresh');
    if (salesRefresh) salesRefresh.addEventListener('click', async () => { await loadLivestock(); renderSales(); });
    const healthRefresh = document.getElementById('health-refresh');
    if (healthRefresh) healthRefresh.addEventListener('click', async () => { await loadLivestock(); renderHealth(); });
    const healthStatusFilter = document.getElementById('health-status-filter');
    if (healthStatusFilter) healthStatusFilter.addEventListener('change', renderHealth);
    const soldRefresh = document.getElementById('sold-refresh');
    if (soldRefresh) soldRefresh.addEventListener('click', loadSoldAnimals);
    const deadRefresh = document.getElementById('dead-refresh');
    if (deadRefresh) deadRefresh.addEventListener('click', loadDeadAnimals);
    const reportsRefresh = document.getElementById('reports-refresh');
    if (reportsRefresh) reportsRefresh.addEventListener('click', async () => { await loadLivestock(); renderReports(); });
    const settingsRefresh = document.getElementById('settings-refresh');
    if (settingsRefresh) settingsRefresh.addEventListener('click', async () => { await loadLivestock(); showAlert('Data refreshed', 'success'); });
    const settingsSuggest = document.getElementById('settings-suggest');
    if (settingsSuggest) settingsSuggest.addEventListener('click', suggestPriceFromSettings);

    document.getElementById('confirm-buy-btn').addEventListener('click', confirmBuy);

    const notificationBell = document.getElementById('notification-bell');
    if (notificationBell) {
        notificationBell.addEventListener('click', () => loadNotifications().then(renderNotifications));
    }
    const markAllRead = document.getElementById('notifications-mark-all');
    if (markAllRead) markAllRead.addEventListener('click', markAllNotificationsRead);

    const saveHealthRecordBtn = document.getElementById('save-health-record-btn');
    if (saveHealthRecordBtn) saveHealthRecordBtn.addEventListener('click', saveHealthRecord);

    const exportAnimals = document.getElementById('export-animals');
    if (exportAnimals) exportAnimals.addEventListener('click', () => exportAnimalReport('ACTIVE', 'animals'));
    const exportSold = document.getElementById('export-sold');
    if (exportSold) exportSold.addEventListener('click', () => exportAnimalReport('SOLD', 'sold-animals'));
    const exportDead = document.getElementById('export-dead');
    if (exportDead) exportDead.addEventListener('click', () => exportAnimalReport('DEAD', 'dead-animals'));
    const exportRequests = document.getElementById('export-requests');
    if (exportRequests) exportRequests.addEventListener('click', exportPurchaseRequestsXlsx);

    const requestsRefresh = document.getElementById('requests-refresh');
    if (requestsRefresh) requestsRefresh.addEventListener('click', loadPurchaseRequests);
    const purchasesRefresh = document.getElementById('purchases-refresh');
    if (purchasesRefresh) purchasesRefresh.addEventListener('click', loadMyPurchases);

    // Auto-close the drawer when resizing from phone/tablet up to desktop
    window.addEventListener('resize', () => {
        if (window.innerWidth >= 992) closeSidebar();
    });
}

/* ---------------- Auth ---------------- */

async function initializeAuth() {
    try {
        const sessionResponse = await fetch('/api/auth/session');
        if (sessionResponse.ok) {
            currentUser = await sessionResponse.json();
            applyAuthState();
            if (currentUser.role === 'BUYER') {
                await loadMarketplace();
                switchView('marketplace');
            } else {
                await loadLivestock();
                renderDashboard();
                switchView('dashboard');
                loadVaccinationReminders();
            }
            loadNotifications().then(renderNotifications);
            setInterval(refreshNotificationBadge, 60000);
            document.body.classList.add('auth-ready');
            document.querySelector('.app-shell')?.removeAttribute('aria-hidden');
            return;
        }
        window.location.replace('/signin.html');
    } catch (error) {
        console.error('Auth initialization error:', error);
        // Could not verify the session - send the user to sign in instead of
        // leaving the dashboard visible
        window.location.replace('/signin.html');
    }
}

async function logout() {
    try {
        await window.livestockFirebaseSignOut?.();
    } catch (firebaseError) {
        console.warn('Firebase sign-out failed:', firebaseError);
    }
    try {
        await fetch('/api/auth/logout', { method: 'POST' });
    } catch (error) {
        console.error('Logout failed:', error);
    }
    currentUser = null;
    cachedAnimals = [];
    cachedSoldAnimals = [];
    cachedDeadAnimals = [];
    window.location.href = '/landing.html';
}

function displayName(user) {
    return (user && user.name && user.name.trim()) || (user ? user.email : '');
}

function initialsFor(user) {
    const base = displayName(user) || '?';
    const parts = base.replace(/@.*/, '').split(/[\s.]+/).filter(Boolean);
    const initials = parts.slice(0, 2).map(p => p.charAt(0).toUpperCase()).join('');
    return initials || '?';
}

function renderAvatar(container, user) {
    if (!container) return;
    const name = displayName(user);
    if (user && user.picture) {
        container.innerHTML = '';
        const img = document.createElement('img');
        img.className = 'avatar-img';
        img.alt = name || 'Profile';
        img.referrerPolicy = 'no-referrer';
        img.onerror = () => { container.innerHTML = `<span class="avatar-initials">${initialsFor(user)}</span>`; };
        img.src = user.picture;
        container.appendChild(img);
    } else {
        container.innerHTML = `<span class="avatar-initials">${initialsFor(user)}</span>`;
    }
}

function applyAuthState() {
    const name = displayName(currentUser);
    const roleLabel = ROLE_LABELS[currentUser.role] || currentUser.role;

    document.getElementById('sidebar-name').textContent = name;
    document.getElementById('sidebar-role').textContent = roleLabel;
    document.getElementById('topbar-name').textContent = name;
    document.getElementById('topbar-role').textContent = roleLabel;
    renderAvatar(document.getElementById('sidebar-avatar'), currentUser);
    renderAvatar(document.getElementById('topbar-avatar'), currentUser);

    document.getElementById('nav-admin').style.display = currentUser.role === 'ADMIN' ? 'block' : 'none';
    document.getElementById('nav-user').style.display = currentUser.role === 'USER' ? 'block' : 'none';
    document.getElementById('nav-buyer').style.display = currentUser.role === 'BUYER' ? 'block' : 'none';
}

/* ---------------- Navigation ---------------- */

function toggleSidebar() {
    document.getElementById('sidebar').classList.toggle('open');
    document.getElementById('sidebar-backdrop').classList.toggle('show');
}

function closeSidebar() {
    document.getElementById('sidebar').classList.remove('open');
    document.getElementById('sidebar-backdrop').classList.remove('show');
}

const VIEW_TITLES = {
    dashboard: ['Dashboard', 'Overview of your livestock inventory and sales performance'],
    animals: ['Animals', 'Live animals currently in your herd'],
    sold: ['Sold Animals', 'Animals that have been sold'],
    dead: ['Dead Animals', 'Animals recorded as dead'],
    archived: ['Archived Animals', 'Inactive records retained for reference'],
    marketplace: ['Marketplace', 'Browse livestock available for sale'],
    users: ['Users', 'Manage user accounts and roles'],
    sales: ['Sales', 'Livestock currently listed for sale'],
    requests: ['Purchase Requests', 'Approve or decline buyer purchase requests'],
    health: ['Health Records', 'Health and vaccination status of your herd'],
    medications: ['Medication Stock', 'Track veterinary product batches, expiry and available stock'],
    reports: ['Reports', 'Reports and analytics'],
    settings: ['Settings', 'Application settings'],
    purchases: ['My Purchases', 'Your purchase requests and their approval status']
};

function switchView(view) {
    if (!VIEW_TITLES[view]) view = currentUser && currentUser.role === 'BUYER' ? 'marketplace' : 'dashboard';
    currentView = view;

    document.querySelectorAll('.nav-link-item').forEach(item => {
        item.classList.toggle('active', item.dataset.view === view);
    });
    document.querySelectorAll('main.main-content > section').forEach(section => {
        section.style.display = section.id === 'view-' + view ? 'block' : 'none';
    });

    const [title, subtitle] = VIEW_TITLES[view];
    document.getElementById('page-title').textContent = title;
    document.getElementById('page-subtitle').textContent = subtitle;

    if (view === 'users') loadUsers();
    if (view === 'marketplace' && cachedMarketplace.length === 0) loadMarketplace();
    if (view === 'animals') {
        // Render whatever is cached immediately, then refresh from the server so
        // the list is never left blank (the initial dashboard load skips the
        // animals table because it runs while currentView is still 'dashboard').
        displayLivestock(currentUser.role === 'ADMIN' ? cachedAnimals : cachedAnimals.filter(isOwnAnimal));
        loadLivestock();
    }
    if (view === 'sold') loadSoldAnimals();
    if (view === 'dead') loadDeadAnimals();
    if (view === 'archived') loadArchivedAnimals();
    if (view === 'sales') loadLivestock().then(renderSales);
    if (view === 'requests') loadPurchaseRequests();
    if (view === 'health') loadLivestock().then(renderHealth);
    if (view === 'medications') loadMedicationStock();
    if (view === 'farm-inventory') loadFarmInventory();
    if (view === 'reports') loadLivestock().then(renderReports);
    if (view === 'settings') renderSettings();
    if (view === 'purchases') renderPurchases();

    closeSidebar();
}
