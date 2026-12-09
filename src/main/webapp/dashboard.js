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
    loadBreedingReminders();
    loadHerdAnalytics();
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



/* ---------------- Expected birth reminders ---------------- */

let cachedBreedingDue = [];

async function loadBreedingReminders() {
    if (!currentUser || currentUser.role === 'BUYER') return;
    try {
        if (typeof getFirebaseAnimalRepository === "function") {
            const firebaseRepository = await getFirebaseAnimalRepository();
            if (firebaseRepository) {
                const breedingRepository = await import("./firebase-breeding-repository.js");
                cachedBreedingDue = await breedingRepository.listMyExpectedBirths();
                renderBreedingReminders();
                return;
            }
        }
        const response = await fetch('/api/livestock/breeding-due');
        if (!response.ok) return;
        cachedBreedingDue = await response.json();
        renderBreedingReminders();
    } catch (error) {
        console.error('Error loading expected birth reminders:', error);
    }
}

function renderBreedingReminders() {
    const card = document.getElementById('breeding-due-card');
    const list = document.getElementById('breeding-due-list');
    if (!card || !list) return;
    list.innerHTML = '';
    if (!cachedBreedingDue.length) {
        card.style.display = 'none';
        return;
    }
    card.style.display = 'block';
    cachedBreedingDue.forEach(item => {
        const row = document.createElement('div');
        row.className = 'd-flex justify-content-between align-items-center border rounded p-2 mb-2';
        const overdue = Number(item.days_until_due) < 0;
        const info = document.createElement('div');
        const title = document.createElement('div');
        title.className = 'fw-semibold';
        title.textContent = item.animal || 'Animal';
        const sub = document.createElement('div');
        sub.className = 'small text-muted';
        const days = Math.abs(Number(item.days_until_due));
        sub.textContent = `Expected birth: ${item.expected_birth_date} · ${overdue ? days + ' day(s) overdue' : 'in ' + days + ' day(s)'}`;
        info.append(title, sub);
        const action = document.createElement('div');
        action.className = 'd-flex align-items-center gap-2';
        const badge = document.createElement('span');
        badge.className = overdue ? 'badge bg-danger' : 'badge bg-warning text-dark';
        badge.textContent = overdue ? 'Overdue' : 'Due soon';
        const view = document.createElement('button');
        view.className = 'btn btn-sm btn-outline-primary';
        view.textContent = 'View';
        view.addEventListener('click', () => viewDetails(item.livestock_id));
        action.append(badge, view);
        row.append(info, action);
        list.appendChild(row);
    });
}


/* ---------------- Filtered herd analytics ---------------- */

let cachedHerdAnalytics = null;
let herdGrowthChart = null;
let analyticsInitialized = false;

document.addEventListener('DOMContentLoaded', () => {
    const from = document.getElementById('analytics-from');
    const to = document.getElementById('analytics-to');
    const farm = document.getElementById('analytics-farm');
    const apply = document.getElementById('analytics-apply');
    if (!from || !to || !apply || analyticsInitialized) return;
    analyticsInitialized = true;
    const today = new Date();
    const start = new Date(today.getFullYear(), today.getMonth() - 6, today.getDate());
    from.value = toLocalDateInput(start);
    to.value = toLocalDateInput(today);
    if (currentUser && currentUser.role !== 'ADMIN') {
        const wrapper = document.getElementById('analytics-farm-wrap');
        if (wrapper) wrapper.style.display = 'none';
    }
    apply.addEventListener('click', loadHerdAnalytics);
    farm?.addEventListener('change', loadHerdAnalytics);
});

function toLocalDateInput(date) {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
}

async function loadHerdAnalytics() {
    const controls = document.getElementById('herd-analytics-controls');
    const widgets = document.getElementById('herd-analytics-widgets');
    if (currentUser?.role === 'BUYER') {
        if (controls) controls.style.display = 'none';
        if (widgets) widgets.style.display = 'none';
        return;
    }
    if (controls) controls.style.display = '';
    if (widgets) widgets.style.display = '';
    const state = document.getElementById('analytics-state');
    const from = document.getElementById('analytics-from')?.value;
    const to = document.getElementById('analytics-to')?.value;
    const farm = document.getElementById('analytics-farm')?.value || 'ALL';
    const farmWrap = document.getElementById('analytics-farm-wrap');
    if (farmWrap && currentUser) farmWrap.style.display = currentUser.role === 'ADMIN' ? '' : 'none';
    if (!state || !from || !to) return;
    if (from > to) {
        state.textContent = 'The start date must be on or before the end date.';
        state.className = 'small text-danger mt-2';
        return;
    }
    state.textContent = 'Loading analytics…';
    state.className = 'small text-muted mt-2';
    setAnalyticsEmptyState('Loading analytics…');
    try {
        const params = new URLSearchParams({ from, to });
        if (currentUser?.role === 'ADMIN') params.set('farm_owner', farm);
        const response = await fetch('/api/livestock/analytics?' + params.toString(), { credentials: 'same-origin' });
        const body = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(body.message || body.error || 'Could not load analytics');
        cachedHerdAnalytics = body;
        populateAnalyticsFarmOptions(body.farm_options || []);
        renderHerdAnalytics(body);
        state.textContent = `Showing ${from} to ${to}` + (farm !== 'ALL' && currentUser?.role === 'ADMIN' ? ` · ${farm}` : ' · all permitted farms');
        state.className = 'small text-muted mt-2';
    } catch (error) {
        state.textContent = error.message || 'Analytics could not be loaded.';
        state.className = 'small text-danger mt-2';
        setAnalyticsEmptyState(error.message || 'Analytics could not be loaded.');
    }
}

function populateAnalyticsFarmOptions(options) {
    const select = document.getElementById('analytics-farm');
    if (!select || currentUser?.role !== 'ADMIN') return;
    const selected = select.value || 'ALL';
    select.innerHTML = '<option value="ALL">All farms</option>';
    options.forEach(option => {
        const item = document.createElement('option');
        item.value = option.email;
        item.textContent = option.name ? `${option.name} · ${option.email}` : option.email;
        select.appendChild(item);
    });
    select.value = options.some(option => option.email === selected) ? selected : 'ALL';
}

function renderHerdAnalytics(data) {
    const herd = data.herd || {};
    const health = data.health || {};
    const breeding = data.breeding || {};
    const growth = data.growth || {};
    setText('analytics-herd-total', herd.total ?? 0);
    renderAnalyticsCounts('analytics-species-list', herd.by_species || {});
    renderAnalyticsCounts('analytics-status-list', herd.by_status || {});
    renderAnalyticsCounts('analytics-sex-list', herd.by_sex || {});
    renderAnalyticsRecent(herd.recent_changes || []);
    setText('analytics-health-upcoming', health.upcoming_count ?? 0);
    setText('analytics-health-overdue', health.overdue_count ?? 0);
    renderAnalyticsHealth(health.tasks || []);
    setText('analytics-pregnancy-count', `${breeding.confirmed_pregnancies ?? 0} confirmed pregnancies`);
    renderAnalyticsBirths(breeding.expected_births || []);
    setText('analytics-growth-count', `${growth.measurement_count ?? 0} recorded measurements`);
    renderAnalyticsGrowth(growth.trend || []);
}

function renderAnalyticsCounts(elementId, counts) {
    const list = document.getElementById(elementId);
    if (!list) return;
    list.innerHTML = '';
    const entries = Object.entries(counts);
    if (!entries.length) {
        const empty = document.createElement('li');
        empty.className = 'text-muted';
        empty.textContent = 'No data';
        list.appendChild(empty);
        return;
    }
    entries.forEach(([label, count]) => {
        const row = document.createElement('li');
        row.className = 'd-flex justify-content-between gap-3';
        const name = document.createElement('span');
        name.textContent = label;
        const value = document.createElement('strong');
        value.textContent = count;
        row.append(name, value);
        list.appendChild(row);
    });
}

function renderAnalyticsRecent(items) {
    const container = document.getElementById('analytics-recent-list');
    if (!container) return;
    container.innerHTML = '';
    if (!items.length) {
        container.textContent = 'No registrations or updates in this date range.';
        return;
    }
    const table = document.createElement('div');
    table.className = 'list-group list-group-flush';
    items.forEach(item => {
        const row = document.createElement('div');
        row.className = 'list-group-item px-0 d-flex justify-content-between gap-3';
        const main = document.createElement('div');
        const title = document.createElement('div');
        title.className = 'fw-semibold';
        title.textContent = `${item.species || 'Animal'} · ${item.id_tag || item.livestock_id}`;
        const sub = document.createElement('div');
        sub.className = 'small text-muted';
        sub.textContent = `${item.change_type === 'REGISTERED' ? 'Registered' : 'Updated'} · ${item.changed_at ? new Date(item.changed_at).toLocaleString() : ''}`;
        main.append(title, sub);
        const view = document.createElement('button');
        view.className = 'btn btn-sm btn-outline-primary align-self-center';
        view.textContent = 'View';
        view.addEventListener('click', () => viewDetails(item.livestock_id));
        row.append(main, view);
        table.appendChild(row);
    });
    container.appendChild(table);
}

function renderAnalyticsHealth(tasks) {
    const container = document.getElementById('analytics-health-list');
    if (!container) return;
    container.innerHTML = '';
    if (!tasks.length) {
        container.textContent = 'No vaccination or treatment tasks fall within this date range.';
        return;
    }
    tasks.forEach(task => {
        const row = document.createElement('div');
        row.className = 'd-flex justify-content-between align-items-center border-bottom py-2 gap-2';
        const info = document.createElement('div');
        const title = document.createElement('div');
        title.className = 'fw-semibold';
        title.textContent = `${task.record_type || 'Health task'} · ${task.livestock_id}`;
        const date = document.createElement('div');
        date.className = 'small text-muted';
        date.textContent = `Due ${task.next_due_date}`;
        info.append(title, date);
        const badge = document.createElement('span');
        badge.className = task.overdue ? 'badge bg-danger' : 'badge bg-warning text-dark';
        badge.textContent = task.overdue ? 'Overdue' : 'Upcoming';
        row.append(info, badge);
        container.appendChild(row);
    });
}

function renderAnalyticsBirths(items) {
    const container = document.getElementById('analytics-birth-list');
    if (!container) return;
    container.innerHTML = '';
    if (!items.length) {
        container.textContent = 'No expected births in this date range.';
        return;
    }
    items.forEach(item => {
        const row = document.createElement('div');
        row.className = 'd-flex justify-content-between align-items-center border-bottom py-2 gap-2';
        const info = document.createElement('div');
        const title = document.createElement('div');
        title.className = 'fw-semibold';
        title.textContent = `Animal ${item.livestock_id}`;
        const sub = document.createElement('div');
        sub.className = 'small text-muted';
        sub.textContent = `Expected ${item.expected_birth_date}`;
        info.append(title, sub);
        const badge = document.createElement('span');
        badge.className = item.overdue ? 'badge bg-danger' : 'badge bg-warning text-dark';
        badge.textContent = item.overdue ? 'Overdue' : `${item.days_until_due} day(s)`;
        row.append(info, badge);
        container.appendChild(row);
    });
}

function renderAnalyticsGrowth(trend) {
    const canvas = document.getElementById('chart-growth');
    const empty = document.getElementById('analytics-growth-empty');
    if (!canvas || typeof Chart === 'undefined') return;
    if (herdGrowthChart) herdGrowthChart.destroy();
    if (!trend.length) {
        if (empty) empty.textContent = 'No recorded weight measurements in this date range. Current animal weight is not substituted.';
        herdGrowthChart = new Chart(canvas, {
            type: 'line',
            data: { labels: [], datasets: [{ label: 'Average recorded weight (kg)', data: [] }] },
            options: { plugins: { legend: { display: false } } }
        });
        return;
    }
    if (empty) empty.textContent = '';
    herdGrowthChart = new Chart(canvas, {
        type: 'line',
        data: {
            labels: trend.map(point => point.month),
            datasets: [{
                label: 'Average recorded weight (kg)',
                data: trend.map(point => point.average_weight_kg),
                borderColor: '#2563eb',
                backgroundColor: 'rgba(37, 99, 235, 0.12)',
                fill: true,
                tension: 0.25
            }]
        },
        options: {
            responsive: true,
            plugins: { legend: { display: true } },
            scales: { y: { beginAtZero: false, title: { display: true, text: 'Weight (kg)' } } }
        }
    });
}

function setAnalyticsEmptyState(message) {
    if (herdGrowthChart) {
        herdGrowthChart.destroy();
        herdGrowthChart = null;
    }
    ['analytics-species-list', 'analytics-status-list', 'analytics-sex-list'].forEach(id => {
        const element = document.getElementById(id);
        if (element) element.textContent = message;
    });
    ['analytics-recent-list', 'analytics-health-list', 'analytics-birth-list'].forEach(id => {
        const element = document.getElementById(id);
        if (element) element.textContent = message;
    });
    setText('analytics-herd-total', '—');
    setText('analytics-health-upcoming', '—');
    setText('analytics-health-overdue', '—');
    setText('analytics-pregnancy-count', message);
    setText('analytics-growth-count', message);
    const empty = document.getElementById('analytics-growth-empty');
    if (empty) empty.textContent = message;
}
