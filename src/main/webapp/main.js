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

    const searchInput = document.getElementById('search-input');
    const healthFilter = document.getElementById('health-filter');
    if (searchInput) {
        searchInput.addEventListener('input', debounce(() => { currentPage = 0; loadLivestock(); }, 400));
    }
    if (healthFilter) {
        healthFilter.addEventListener('change', () => { currentPage = 0; loadLivestock(); });
    }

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
    marketplace: ['Marketplace', 'Browse livestock available for sale'],
    users: ['Users', 'Manage user accounts and roles'],
    sales: ['Sales', 'Livestock currently listed for sale'],
    requests: ['Purchase Requests', 'Approve or decline buyer purchase requests'],
    health: ['Health Records', 'Health and vaccination status of your herd'],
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
    if (view === 'sales') loadLivestock().then(renderSales);
    if (view === 'requests') loadPurchaseRequests();
    if (view === 'health') loadLivestock().then(renderHealth);
    if (view === 'reports') loadLivestock().then(renderReports);
    if (view === 'settings') renderSettings();
    if (view === 'purchases') renderPurchases();

    closeSidebar();
}

/* ---------------- Dashboard ---------------- */

function renderDashboard() {
    const animals = visibleAnimals();
    const total = animals.length;
    const healthy = animals.filter(a => a.health_status === 'Healthy').length;
    const sick = total - healthy;
    const ages = animals.map(a => a.age).filter(v => v !== null && v !== undefined);
    const weights = animals.map(a => a.weight).filter(v => v !== null && v !== undefined);
    const avgAge = ages.length ? (ages.reduce((s, v) => s + v, 0) / ages.length) : 0;
    const avgWeight = weights.length ? (weights.reduce((s, v) => s + v, 0) / weights.length) : 0;

    setText('stat-total', total);
    setText('stat-healthy', healthy);
    setText('stat-sick', sick);
    setText('stat-healthy-sub', total ? `${Math.round((healthy / total) * 100)}% of total animals` : 'No animals yet');
    setText('stat-sick-sub', total ? `${Math.round((sick / total) * 100)}% of total animals` : 'No animals yet');
    document.getElementById('stat-avg-age').innerHTML = `${round1(avgAge)} <small class="fs-6 text-muted">yrs</small>`;
    document.getElementById('stat-avg-weight').innerHTML = `${round1(avgWeight)} <small class="fs-6 text-muted">kg</small>`;

    renderSpeciesChart(animals);
    renderHealthChart(healthy, sick, total);
    renderTrendChart(animals);
    renderVaccinationReminders();
}

/* ---------------- Vaccination reminders ---------------- */

let cachedVaccinationsDue = [];

async function loadVaccinationReminders() {
    if (!currentUser || currentUser.role === 'BUYER') return;
    try {
        const response = await fetch('/api/livestock/vaccinations-due');
        if (!response.ok) return;
        cachedVaccinationsDue = await response.json();
        renderVaccinationReminders();
    } catch (error) {
        console.error('Error loading vaccination reminders:', error);
    }
}

function renderVaccinationReminders() {
    const card = document.getElementById('vaccination-due-card');
    const list = document.getElementById('vaccination-due-list');
    if (!card || !list) return;
    list.innerHTML = '';
    if (cachedVaccinationsDue.length === 0) {
        card.style.display = 'none';
        return;
    }
    card.style.display = 'block';
    cachedVaccinationsDue.forEach(item => {
        const row = document.createElement('div');
        row.className = 'd-flex justify-content-between align-items-center border rounded p-2 mb-2';
        const overdue = !!item.overdue;
        const badge = overdue
            ? '<span class="badge bg-danger">Overdue</span>'
            : '<span class="badge bg-warning text-dark">Due soon</span>';
        const info = document.createElement('div');
        const label = document.createElement('div');
        label.className = 'fw-semibold';
        label.textContent = `${item.species || 'Animal'} ${item.id_tag ? '(' + item.id_tag + ')' : ''}`;
        const sub = document.createElement('div');
        sub.className = 'small text-muted';
        sub.textContent = `${item.record_type || 'Vaccination'} due ${item.next_due_date || ''}`
            + (item.days_until_due !== null && item.days_until_due !== undefined
                ? (overdue
                    ? ` - ${Math.abs(item.days_until_due)} day(s) overdue`
                    : ` - in ${item.days_until_due} day(s)`)
                : '');
        info.appendChild(label);
        info.appendChild(sub);
        const right = document.createElement('div');
        right.className = 'd-flex align-items-center gap-2';
        right.insertAdjacentHTML('beforeend', badge);
        const viewBtn = document.createElement('button');
        viewBtn.className = 'btn btn-sm btn-outline-primary';
        viewBtn.textContent = 'View';
        viewBtn.addEventListener('click', () => viewDetails(item.livestock_id));
        right.appendChild(viewBtn);
        row.appendChild(info);
        row.appendChild(right);
        list.appendChild(row);
    });
}

function visibleAnimals() {
    if (!currentUser) return [];
    if (currentUser.role === 'ADMIN') return cachedAnimals;
    if (currentUser.role === 'BUYER') return cachedMarketplace;
    return cachedAnimals.filter(isOwnAnimal);
}

function countBy(items, keyFn) {
    const counts = {};
    items.forEach(item => {
        const key = keyFn(item) || 'Other';
        counts[key] = (counts[key] || 0) + 1;
    });
    return counts;
}

function drawDonut(canvasId, legendId, counts, total) {
    const canvas = document.getElementById(canvasId);
    const legend = document.getElementById(legendId);
    if (!canvas || typeof Chart === 'undefined') return;
    if (canvas._chart) canvas._chart.destroy();

    const labels = Object.keys(counts);
    const data = labels.map(l => counts[l]);
    const colors = labels.map((_, i) => SPECIES_COLORS[i % SPECIES_COLORS.length]);

    if (labels.length === 0) {
        legend.innerHTML = '<li class="text-muted">No data yet</li>';
        canvas._chart = new Chart(canvas, {
            type: 'doughnut',
            data: { labels: ['No data'], datasets: [{ data: [1], backgroundColor: ['#e9edf3'] }] },
            options: { plugins: { legend: { display: false }, tooltip: { enabled: false } }, cutout: '70%' }
        });
        return;
    }

    canvas._chart = new Chart(canvas, {
        type: 'doughnut',
        data: { labels, datasets: [{ data, backgroundColor: colors, borderWidth: 2, borderColor: '#fff' }] },
        options: { plugins: { legend: { display: false } }, cutout: '70%' }
    });

    legend.innerHTML = labels.map((label, i) => {
        const pct = total ? Math.round((counts[label] / total) * 1000) / 10 : 0;
        return `<li><span class="dot" style="background:${colors[i]}"></span>${label}<span class="val">${counts[label]} (${pct}%)</span></li>`;
    }).join('');
}

function renderSpeciesChart(animals) {
    drawDonut('chart-species', 'legend-species', countBy(animals, a => a.species), animals.length);
}

function renderHealthChart(healthy, sick, total) {
    const counts = {};
    if (healthy > 0) counts['Healthy'] = healthy;
    if (sick > 0) counts['Sick / Not Healthy'] = sick;
    drawDonut('chart-health', 'legend-health', counts, total);
}

function renderTrendChart(animals) {
    const canvas = document.getElementById('chart-trend');
    if (!canvas || typeof Chart === 'undefined') return;
    if (canvas._chart) canvas._chart.destroy();

    const now = new Date();
    const labels = [];
    const buckets = {};
    for (let i = 5; i >= 0; i--) {
        const d = new Date(now.getFullYear(), now.getMonth() - i, 1);
        const key = `${d.getFullYear()}-${d.getMonth()}`;
        labels.push(d.toLocaleString('default', { month: 'short' }));
        buckets[key] = 0;
    }
    animals.forEach(a => {
        const created = a.created_at ? new Date(a.created_at) : null;
        if (created && !Number.isNaN(created.getTime())) {
            const key = `${created.getFullYear()}-${created.getMonth()}`;
            if (key in buckets) buckets[key]++;
        }
    });

    canvas._chart = new Chart(canvas, {
        type: 'line',
        data: {
            labels,
            datasets: [{
                label: 'Animals Registered',
                data: Object.values(buckets),
                borderColor: '#2f6bff',
                backgroundColor: 'rgba(47, 107, 255, 0.12)',
                fill: true,
                tension: 0.35,
                pointBackgroundColor: '#2f6bff'
            }]
        },
        options: {
            plugins: { legend: { display: false } },
            scales: { y: { beginAtZero: true, ticks: { precision: 0 } } }
        }
    });
}

/* ---------------- Animals (list) ---------------- */

