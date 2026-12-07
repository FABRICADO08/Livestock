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
