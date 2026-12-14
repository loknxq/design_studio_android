'use strict';

const app = {
  token: null,
  user: null,
  refreshPromise: null,
  sessionNumber: 0,
  closingSession: false,
  page: 'orders',
  clients: [],
  designers: []
};

const statusNames = {
  NEW: 'Новый',
  IN_PROGRESS: 'В работе',
  DONE: 'Завершён',
  CANCELLED: 'Отменён'
};
const priorityNames = {LOW: 'Низкий', MEDIUM: 'Средний', HIGH: 'Высокий'};
const roleNames = {VIEWER: 'Наблюдатель', MANAGER: 'Менеджер', ADMIN: 'Администратор'};

function byId(id) {
  return document.getElementById(id);
}

function isAdmin() {
  return Boolean(app.user && app.user.roles.includes('ADMIN'));
}

function canEditOrders() {
  return Boolean(app.user && (isAdmin() || app.user.roles.includes('MANAGER')));
}

function highestRole(user) {
  if (user.roles.includes('ADMIN')) return 'ADMIN';
  if (user.roles.includes('MANAGER')) return 'MANAGER';
  return 'VIEWER';
}

function showText(id, text, isError = false) {
  const target = byId(id);
  target.textContent = text;
  target.hidden = !text;
  target.className = isError ? 'error' : 'message';
}

function clearError(id) {
  byId(id).hidden = true;
  byId(id).textContent = '';
}

function money(value) {
  return Number(value || 0).toLocaleString('ru-RU', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2
  });
}

function dateTime(value) {
  if (!value) return '—';
  return new Date(value).toLocaleString('ru-RU');
}

function element(tag, text, className) {
  const result = document.createElement(tag);
  if (text !== undefined && text !== null) result.textContent = String(text);
  if (className) result.className = className;
  return result;
}

// Данные сервера вставляются через textContent, а не как HTML.
function tableRow(body, values) {
  const row = element('tr');
  for (const value of values) {
    const cell = element('td');
    if (value instanceof Node) cell.append(value);
    else cell.textContent = value === null || value === undefined ? '—' : String(value);
    row.append(cell);
  }
  body.append(row);
  return row;
}

function emptyTable(body, columns, message = 'Записей нет.') {
  if (body.children.length > 0) return;
  const row = tableRow(body, [message]);
  row.firstElementChild.colSpan = columns;
}

function detailRow(list, title, value) {
  list.append(element('dt', title), element('dd', value === null || value === undefined ? '—' : value));
}

async function runAction(action, errorId = 'message', button = null) {
  if (button && button.getAttribute('aria-busy') === 'true') return;
  if (button) button.setAttribute('aria-busy', 'true');
  try {
    await action();
  } catch (error) {
    const target = byId(errorId);
    // После завершения сессии форма уже скрыта, поэтому ошибку показываем сверху.
    const dialog = target ? target.closest('dialog') : null;
    const visibleTarget = target && !target.parentElement.closest('[hidden]') && (!dialog || dialog.open);
    showText(visibleTarget ? errorId : 'message', error.message || 'Не удалось выполнить действие.', true);
  } finally {
    if (button) button.removeAttribute('aria-busy');
  }
}

function actionButton(text, action, errorId = 'message', className = 'secondary') {
  const button = element('button', text, className);
  button.type = 'button';
  button.addEventListener('click', () => runAction(action, errorId, button));
  return button;
}

function bindClick(id, action, errorId = 'message') {
  const button = byId(id);
  button.addEventListener('click', () => runAction(action, errorId, button));
}

function bindForm(id, errorId, action) {
  const form = byId(id);
  form.addEventListener('submit', event => {
    event.preventDefault();
    if (form.getAttribute('aria-busy') === 'true') return;
    clearError(errorId);
    runAction(() => action(form), errorId, form);
  });
}

function jsonRequest(method, body) {
  return {method: method, body: JSON.stringify(body)};
}

async function responseError(response) {
  let data = {};
  try {
    data = await response.json();
  } catch {
  }
  let message = data.message || 'Ошибка сервера: ' + response.status;
  for (const [field, description] of Object.entries(data.validationErrors || {})) {
    message += '\n' + field + ': ' + description;
  }
  if (data.correlationId) message += '\nНомер запроса: ' + data.correlationId;
  const error = new Error(message);
  error.status = response.status;
  error.code = data.code;
  return error;
}

async function api(path, options = {}, retry = true) {
  if (app.closingSession) throw new Error('Завершается сеанс пользователя.');
  const session = app.sessionNumber;
  const headers = new Headers(options.headers || {});
  if (app.token) headers.set('Authorization', 'Bearer ' + app.token);
  if (options.body && !(options.body instanceof FormData)) headers.set('Content-Type', 'application/json');
  let response;
  try {
    response = await fetch('/api' + path, {...options, headers: headers, credentials: 'same-origin'});
  } catch {
    throw new Error('Нет связи с сервером. Проверьте, запущен ли проект.');
  }
  if (session !== app.sessionNumber) throw new Error('Сеанс пользователя изменился.');
  if (response.status === 401 && !path.startsWith('/auth/login')) {
    let refreshed = false;
    if (retry && !app.closingSession) refreshed = await refreshAccessToken();
    // Во время выхода переключить экран должен сам logout, а не старый запрос.
    if (app.closingSession || session !== app.sessionNumber) {
      throw new Error('Сеанс пользователя завершён.');
    }
    if (refreshed) return api(path, options, false);
    showLogin();
    throw new Error('Сеанс завершён. Войдите снова.');
  }
  if (!response.ok) throw await responseError(response);
  if (response.status === 204) return null;
  if ((response.headers.get('Content-Type') || '').includes('application/json')) return response.json();
  return response;
}

function showPagination(prefix, data) {
  const page = data.totalPages === 0 ? 0 : data.page + 1;
  byId(prefix + '-page').textContent = 'Страница ' + page + ' из ' + data.totalPages + '. Всего: ' + data.totalElements;
  byId(prefix + '-prev').disabled = data.first;
  byId(prefix + '-next').disabled = data.last;
}

function fillReferenceSelect(select, records, selectedId = '', includeInactive = false) {
  select.replaceChildren(new Option(includeInactive ? 'Все' : 'Выберите запись', ''));
  for (const record of records) {
    if (!includeInactive && !record.active && record.id !== selectedId) continue;
    let name = record.fullName;
    if (!record.active) name += ' (отключён)';
    select.add(new Option(name, record.id));
  }
  select.value = selectedId;
}
