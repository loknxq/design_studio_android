'use strict';

let editingClient = null;
let editingDesigner = null;

async function loadReferences() {
  const [clients, designers] = await Promise.all([api('/clients'), api('/designers')]);
  app.clients = clients;
  app.designers = designers;
  fillReferenceSelect(byId('filter-client'), clients, byId('filter-client').value, true);
  fillReferenceSelect(byId('filter-designer'), designers, byId('filter-designer').value, true);
}

function renderClients() {
  const body = byId('clients-body');
  body.replaceChildren();
  for (const client of app.clients) {
    const values = [client.fullName, client.email, client.phone, client.active ? 'Да' : 'Нет'];
    if (isAdmin()) {
      const actions = element('div', '', 'actions');
      actions.append(actionButton('Изменить', () => openClientForm(client)));
      actions.append(actionButton(client.active ? 'Отключить' : 'Включить', () => toggleClient(client)));
      values.push(actions);
    }
    tableRow(body, values);
  }
  emptyTable(body, isAdmin() ? 5 : 4);
}

function openClientForm(client = null) {
  editingClient = client;
  const form = byId('client-form');
  form.reset();
  clearError('client-error');
  byId('client-form-title').textContent = client ? 'Изменить клиента' : 'Добавить клиента';
  if (client) {
    form.elements.fullName.value = client.fullName;
    form.elements.email.value = client.email;
    form.elements.phone.value = client.phone;
    form.elements.active.checked = client.active;
  }
  byId('client-dialog').showModal();
}

async function saveClient(form) {
  const body = {
    fullName: form.elements.fullName.value.trim(),
    email: form.elements.email.value.trim(),
    phone: form.elements.phone.value.trim(),
    active: form.elements.active.checked
  };
  if (editingClient) body.version = editingClient.version;
  const path = editingClient ? '/clients/' + editingClient.id : '/clients';
  await api(path, jsonRequest(editingClient ? 'PUT' : 'POST', body));
  byId('client-dialog').close();
  await loadReferences();
  renderClients();
  showText('message', 'Клиент сохранён.');
}

async function toggleClient(client) {
  if (client.active && !confirm('Отключить клиента ' + client.fullName + '? История заказов сохранится.')) return;
  await api('/clients/' + client.id, jsonRequest('PUT', {
    fullName: client.fullName,
    email: client.email,
    phone: client.phone,
    active: !client.active,
    version: client.version
  }));
  await loadReferences();
  renderClients();
}

function renderDesigners() {
  const body = byId('designers-body');
  body.replaceChildren();
  for (const designer of app.designers) {
    const values = [designer.fullName, designer.specialization, designer.email, designer.active ? 'Да' : 'Нет'];
    if (isAdmin()) {
      const actions = element('div', '', 'actions');
      actions.append(actionButton('Изменить', () => openDesignerForm(designer)));
      actions.append(actionButton(designer.active ? 'Отключить' : 'Включить', () => toggleDesigner(designer)));
      values.push(actions);
    }
    tableRow(body, values);
  }
  emptyTable(body, isAdmin() ? 5 : 4);
}

function openDesignerForm(designer = null) {
  editingDesigner = designer;
  const form = byId('designer-form');
  form.reset();
  clearError('designer-error');
  byId('designer-form-title').textContent = designer ? 'Изменить дизайнера' : 'Добавить дизайнера';
  if (designer) {
    form.elements.fullName.value = designer.fullName;
    form.elements.specialization.value = designer.specialization;
    form.elements.email.value = designer.email;
    form.elements.active.checked = designer.active;
  }
  byId('designer-dialog').showModal();
}

async function saveDesigner(form) {
  const body = {
    fullName: form.elements.fullName.value.trim(),
    specialization: form.elements.specialization.value.trim(),
    email: form.elements.email.value.trim(),
    active: form.elements.active.checked
  };
  if (editingDesigner) body.version = editingDesigner.version;
  const path = editingDesigner ? '/designers/' + editingDesigner.id : '/designers';
  await api(path, jsonRequest(editingDesigner ? 'PUT' : 'POST', body));
  byId('designer-dialog').close();
  await loadReferences();
  renderDesigners();
  showText('message', 'Дизайнер сохранён.');
}

async function toggleDesigner(designer) {
  if (designer.active && !confirm('Отключить дизайнера ' + designer.fullName + '? История заказов сохранится.')) return;
  await api('/designers/' + designer.id, jsonRequest('PUT', {
    fullName: designer.fullName,
    specialization: designer.specialization,
    email: designer.email,
    active: !designer.active,
    version: designer.version
  }));
  await loadReferences();
  renderDesigners();
}

function renderSummaryGroup(id, values, names = {}) {
  const body = byId(id);
  body.replaceChildren();
  for (const [name, count] of Object.entries(values)) tableRow(body, [names[name] || name, count]);
  emptyTable(body, 2);
}

async function loadSummary() {
  const data = await api('/analytics/summary');
  const body = byId('summary-body');
  body.replaceChildren();
  tableRow(body, ['Всего заказов', data.total]);
  tableRow(body, ['Активных заказов', data.active]);
  tableRow(body, ['В архиве', data.archived]);
  tableRow(body, ['Срочных активных заказов', data.urgent]);
  tableRow(body, ['Средняя сумма, руб.', money(data.averagePrice)]);
  renderSummaryGroup('summary-clients', data.byClient);
  renderSummaryGroup('summary-designers', data.byDesigner);
  renderSummaryGroup('summary-statuses', data.byStatus, statusNames);
  renderSummaryGroup('summary-priorities', data.byPriority, priorityNames);
}

function initReferences() {
  bindClick('add-client', () => openClientForm());
  bindClick('add-designer', () => openDesignerForm());
  bindForm('client-form', 'client-error', saveClient);
  bindForm('designer-form', 'designer-error', saveDesigner);
  bindClick('reload-summary', loadSummary);
}
