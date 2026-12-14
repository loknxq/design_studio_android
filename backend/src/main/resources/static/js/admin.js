'use strict';

const admin = {
  userPage: 0,
  userRequest: 0,
  editingUser: null,
  resettingUser: null,
  auditPage: 0,
  auditRequest: 0
};

function resetAdminPages() {
  admin.userPage = 0;
  admin.auditPage = 0;
  admin.userRequest++;
  admin.auditRequest++;
  admin.editingUser = null;
  admin.resettingUser = null;
  byId('user-filters').reset();
  byId('audit-filters').reset();
  byId('users-body').replaceChildren();
  byId('audit-body').replaceChildren();
}

async function loadUsers() {
  const request = ++admin.userRequest;
  const filters = byId('user-filters').elements;
  const query = new URLSearchParams({page: admin.userPage, size: filters.size.value, sort: filters.sort.value});
  const data = await api('/admin/users?' + query);
  if (request !== admin.userRequest) return;
  const body = byId('users-body');
  body.replaceChildren();
  for (const user of data.content) {
    const actions = element('div', '', 'actions');
    actions.append(actionButton('Изменить', () => openUserForm(user)));
    actions.append(actionButton('Сбросить пароль', () => openResetPassword(user)));
    const toggle = actionButton(user.enabled ? 'Отключить' : 'Включить', () => toggleUser(user));
    toggle.disabled = user.id === app.user.id;
    actions.append(toggle);
    let state = user.enabled ? 'Включён' : 'Отключён';
    if (user.passwordChangeRequired) state += '. Нужна смена пароля';
    if (user.lockedUntil && new Date(user.lockedUntil) > new Date()) state += '. Блокировка до ' + dateTime(user.lockedUntil);
    const roles = user.roles.map(role => roleNames[role]).join(', ');
    tableRow(body, [user.displayName, user.email, roles, state, actions]);
  }
  emptyTable(body, 5);
  showPagination('users', data);
}

// Генерация нужна только для выдачи нового временного пароля.
function generatePassword() {
  const random = crypto.getRandomValues(new Uint8Array(12));
  let password = 'Ds7!';
  for (const value of random) password += value.toString(16).padStart(2, '0');
  return password;
}

function openUserForm(user = null) {
  admin.editingUser = user;
  const form = byId('user-form');
  form.reset();
  clearError('user-error');
  byId('user-form-title').textContent = user ? 'Изменить пользователя' : 'Добавить пользователя';
  byId('user-enabled-field').hidden = !user;
  byId('user-password-field').hidden = Boolean(user);
  form.elements.temporaryPassword.required = !user;
  form.elements.temporaryPassword.disabled = Boolean(user);
  form.elements.roleViewer.checked = !user;
  if (user) {
    form.elements.displayName.value = user.displayName;
    form.elements.email.value = user.email;
    form.elements.enabled.checked = user.enabled;
    form.elements.roleViewer.checked = user.roles.includes('VIEWER');
    form.elements.roleManager.checked = user.roles.includes('MANAGER');
    form.elements.roleAdmin.checked = user.roles.includes('ADMIN');
  } else {
    form.elements.temporaryPassword.value = generatePassword();
  }
  byId('user-dialog').showModal();
}

async function saveUser(form) {
  const roles = [];
  if (form.elements.roleViewer.checked) roles.push('VIEWER');
  if (form.elements.roleManager.checked) roles.push('MANAGER');
  if (form.elements.roleAdmin.checked) roles.push('ADMIN');
  if (roles.length === 0) throw new Error('Выберите хотя бы одну роль.');
  const body = {
    email: form.elements.email.value.trim(),
    displayName: form.elements.displayName.value.trim(),
    roles: roles
  };
  let path = '/admin/users';
  let method = 'POST';
  if (admin.editingUser) {
    path += '/' + admin.editingUser.id;
    method = 'PUT';
    body.enabled = form.elements.enabled.checked;
    body.version = admin.editingUser.version;
  } else {
    body.temporaryPassword = form.elements.temporaryPassword.value;
    validatePassword(body.temporaryPassword, body.email);
  }
  await api(path, jsonRequest(method, body));
  byId('user-dialog').close();
  form.elements.temporaryPassword.value = '';
  if (admin.editingUser && admin.editingUser.id === app.user.id) {
    app.user = await api('/auth/me');
    updateUserHeader();
  }
  await loadUsers();
  showText('message', 'Пользователь сохранён.');
}

async function toggleUser(user) {
  if (user.enabled && !confirm('Отключить пользователя ' + user.email + '? Его текущие сеансы завершатся.')) return;
  await api('/admin/users/' + user.id, jsonRequest('PUT', {
    email: user.email,
    displayName: user.displayName,
    roles: user.roles,
    enabled: !user.enabled,
    version: user.version
  }));
  await loadUsers();
}

function openResetPassword(user) {
  admin.resettingUser = user;
  const form = byId('reset-password-form');
  form.reset();
  clearError('reset-password-error');
  byId('reset-password-user').textContent = user.displayName + ' — ' + user.email;
  form.elements.temporaryPassword.value = generatePassword();
  byId('reset-password-dialog').showModal();
}

async function resetUserPassword(form) {
  const user = admin.resettingUser;
  const password = form.elements.temporaryPassword.value;
  validatePassword(password, user.email);
  await api('/admin/users/' + user.id + '/reset-password', jsonRequest('POST', {temporaryPassword: password}));
  byId('reset-password-dialog').close();
  form.reset();
  if (user.id === app.user.id) {
    showLogin();
    showText('message', 'Ваш пароль сброшен. Войдите с новым временным паролем.');
  } else {
    await loadUsers();
    showText('message', 'Пароль пользователя сброшен. При входе он должен заменить временный пароль.');
  }
}

async function loadAudit() {
  const request = ++admin.auditRequest;
  const filters = byId('audit-filters').elements;
  const query = new URLSearchParams({
    page: admin.auditPage,
    size: filters.size.value,
    sort: filters.sort.value,
    q: filters.q.value.trim()
  });
  const data = await api('/admin/audit?' + query);
  if (request !== admin.auditRequest) return;
  const body = byId('audit-body');
  body.replaceChildren();
  for (const event of data.content) {
    const button = actionButton('Подробнее', () => openAuditDetails(event));
    tableRow(body, [dateTime(event.occurredAt), event.actorEmail, event.eventType, event.summary, button]);
  }
  emptyTable(body, 5);
  showPagination('audit', data);
}

function openAuditDetails(event) {
  const list = byId('audit-details');
  list.replaceChildren();
  const values = {
    'Время': dateTime(event.occurredAt),
    'Пользователь': event.actorEmail,
    'ID пользователя': event.actorId,
    'Событие': event.eventType,
    'Сущность': event.entityType,
    'UUID сущности': event.entityId,
    'Описание': event.summary,
    'Номер запроса': event.correlationId,
    'IP-адрес': event.ipAddress
  };
  for (const [title, value] of Object.entries(values)) detailRow(list, title, value);
  let details = event.detailsJson || '';
  try {
    if (details) details = JSON.stringify(JSON.parse(details), null, 2);
  } catch {
    // Даже если детали не являются JSON, показываем их обычным текстом.
  }
  byId('audit-json').textContent = details;
  byId('audit-json').hidden = !details;
  byId('audit-dialog').showModal();
}

function initAdmin() {
  bindClick('add-user', () => openUserForm());
  bindForm('user-form', 'user-error', saveUser);
  bindForm('reset-password-form', 'reset-password-error', resetUserPassword);
  bindClick('generate-user-password', () => {
    byId('user-form').elements.temporaryPassword.value = generatePassword();
  });
  bindClick('generate-reset-password', () => {
    byId('reset-password-form').elements.temporaryPassword.value = generatePassword();
  });
  bindForm('user-filters', 'message', async () => { admin.userPage = 0; await loadUsers(); });
  bindClick('users-prev', async () => { admin.userPage--; await loadUsers(); });
  bindClick('users-next', async () => { admin.userPage++; await loadUsers(); });
  bindForm('audit-filters', 'message', async () => { admin.auditPage = 0; await loadAudit(); });
  bindClick('audit-prev', async () => { admin.auditPage--; await loadAudit(); });
  bindClick('audit-next', async () => { admin.auditPage++; await loadAudit(); });
}
