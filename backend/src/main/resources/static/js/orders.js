'use strict';

const orders = {
  page: 0,
  size: 10,
  query: 'archived:false',
  sort: 'updatedAt,desc',
  rows: [],
  selected: new Set(),
  requestNumber: 0,
  current: null,
  editing: null,
  editingNote: null,
  importFile: null,
  importMode: null,
  importRequest: 0
};

function resetOrders() {
  orders.page = 0;
  orders.size = 10;
  orders.query = 'archived:false';
  orders.sort = 'updatedAt,desc';
  orders.rows = [];
  orders.selected.clear();
  orders.requestNumber++;
  orders.current = null;
  orders.editing = null;
  orders.editingNote = null;
  byId('order-filters').reset();
  byId('bulk-form').reset();
  updateBulkFields();
  clearError('bulk-result');
  clearError('bulk-error');
  byId('orders-body').replaceChildren();
  clearImportPreview();
}

function readOrderFilters() {
  const fields = byId('order-filters').elements;
  const parts = [];
  if (fields.q.value.trim()) parts.push(fields.q.value.trim());
  const filters = {
    status: fields.status.value,
    client: fields.clientId.value,
    designer: fields.designerId.value,
    urgent: fields.urgent.value,
    priority: fields.priority.value,
    archived: fields.archived.value
  };
  for (const [key, value] of Object.entries(filters)) {
    if (value) parts.push(key + ':' + value);
  }
  if (fields.tag.value.trim()) parts.push('tag:' + JSON.stringify(fields.tag.value.trim()));
  if (fields.price.value !== '') parts.push('price' + fields.priceOp.value + fields.price.value);
  orders.query = parts.join(' ');
  orders.sort = fields.sort.value;
  orders.size = Number(fields.size.value);
  orders.page = 0;
}

async function loadOrders() {
  const requestNumber = ++orders.requestNumber;
  const query = new URLSearchParams({
    q: orders.query,
    page: orders.page,
    size: orders.size,
    sort: orders.sort
  });
  byId('orders-info').textContent = 'Загрузка заказов…';
  const data = await api('/orders?' + query);
  // Поздний ответ старого фильтра не должен заменить новый список.
  if (requestNumber !== orders.requestNumber) return;
  if (data.content.length === 0 && data.page > 0 && data.totalPages > 0) {
    orders.page = data.totalPages - 1;
    await loadOrders();
    return;
  }
  orders.rows = data.content;
  orders.selected.clear();
  renderOrders();
  showPagination('orders', data);
  byId('orders-info').textContent = 'Найдено заказов: ' + data.totalElements;
}

function renderOrders() {
  const body = byId('orders-body');
  body.replaceChildren();
  for (const order of orders.rows) {
    const cells = [];
    if (canEditOrders()) {
      const checkbox = element('input');
      checkbox.type = 'checkbox';
      checkbox.value = order.id;
      checkbox.setAttribute('aria-label', 'Выбрать ' + order.externalId);
      checkbox.addEventListener('change', () => {
        if (checkbox.checked) orders.selected.add(order.id);
        else orders.selected.delete(order.id);
        updateSelectedCount();
      });
      cells.push(checkbox);
    }
    let title = order.title;
    if (order.archived) title += ' (архив)';
    const actions = element('div', '', 'actions');
    actions.append(actionButton('Открыть', () => openOrderCard(order.id)));
    const status = element('span', statusNames[order.status], 'status-badge status-' + order.status.toLowerCase());
    const priority = element('span', priorityNames[order.priority], 'priority-badge priority-' + order.priority.toLowerCase());
    cells.push(order.externalId, title, order.clientName, order.designerName,
      money(order.price), status, priority, actions);
    tableRow(body, cells);
  }
  emptyTable(body, canEditOrders() ? 9 : 8, 'Заказы не найдены. Измените условия поиска.');
  updateSelectedCount();
}

function updateSelectedCount() {
  byId('selected-count').textContent = 'Выбрано: ' + orders.selected.size;
  byId('bulk-submit').disabled = orders.selected.size === 0;
  const all = byId('select-all-orders');
  all.checked = orders.rows.length > 0 && orders.selected.size === orders.rows.length;
  all.indeterminate = orders.selected.size > 0 && !all.checked;
}

async function openOrderForm(orderId = null) {
  if (!canEditOrders()) throw new Error('Для изменения заказов нужна роль менеджера.');
  await loadReferences();
  orders.editing = orderId ? await api('/orders/' + orderId) : null;
  const order = orders.editing;
  if (order && order.archived) throw new Error('Сначала восстановите заказ из архива.');
  const form = byId('order-form');
  form.reset();
  clearError('order-error');
  byId('order-form-title').textContent = order ? 'Изменить заказ' : 'Добавить заказ';
  fillReferenceSelect(form.elements.clientId, app.clients, order ? order.clientId : '');
  fillReferenceSelect(form.elements.designerId, app.designers, order ? order.designerId : '');
  if (order) {
    for (const field of ['externalId', 'title', 'description', 'price', 'status', 'createdDate']) {
      form.elements[field].value = order[field];
    }
    form.elements.tags.value = order.tags.join('\n');
    form.elements.urgent.checked = order.urgent;
  } else {
    const today = new Date();
    today.setMinutes(today.getMinutes() - today.getTimezoneOffset());
    form.elements.createdDate.value = today.toISOString().slice(0, 10);
  }
  byId('order-card').close();
  byId('order-dialog').showModal();
}

async function saveOrder(form) {
  const fields = form.elements;
  const tags = fields.tags.value.split(/\r?\n/).map(tag => tag.trim()).filter(Boolean);
  if (tags.length > 20 || tags.some(tag => tag.length > 50 || /[;|\r\n]/.test(tag))) {
    throw new Error('Допустимо до 20 тегов, каждый до 50 символов, без ; и |.');
  }
  const body = {
    externalId: fields.externalId.value.trim(),
    title: fields.title.value.trim(),
    description: fields.description.value.trim(),
    price: fields.price.value,
    status: fields.status.value,
    createdDate: fields.createdDate.value,
    clientId: fields.clientId.value,
    designerId: fields.designerId.value,
    urgent: fields.urgent.checked,
    tags: tags
  };
  let path = '/orders';
  let method = 'POST';
  if (orders.editing) {
    path += '/' + orders.editing.id;
    method = 'PUT';
    body.version = orders.editing.version;
  }
  await api(path, jsonRequest(method, body));
  byId('order-dialog').close();
  await loadOrders();
  showText('message', 'Заказ сохранён.');
}

async function openOrderCard(id) {
  const [order, notes] = await Promise.all([
    api('/orders/' + id),
    api('/orders/' + id + '/notes')
  ]);
  orders.current = order;
  byId('order-card-title').textContent = order.externalId + ' — ' + order.title;
  const details = byId('order-details');
  details.replaceChildren();
  const values = {
    'UUID': order.id,
    'Описание': order.description,
    'Клиент': order.clientName,
    'Дизайнер': order.designerName,
    'Сумма, руб.': money(order.price),
    'Статус': statusNames[order.status],
    'Срочный': order.urgent ? 'Да' : 'Нет',
    'Приоритет': priorityNames[order.priority],
    'Теги': order.tags.join(', ') || '—',
    'Дата заказа': order.createdDate,
    'Создан': dateTime(order.createdAt),
    'Изменён': dateTime(order.updatedAt),
    'Архив': order.archived ? 'Да, ' + dateTime(order.archivedAt) : 'Нет',
    'Версия': order.version
  };
  for (const [title, value] of Object.entries(values)) detailRow(details, title, value);
  clearError('card-error');
  const actions = byId('order-card-actions');
  actions.replaceChildren();
  if (canEditOrders()) {
    if (!order.archived) {
      actions.append(actionButton('Изменить заказ', () => openOrderForm(order.id), 'card-error'));
      actions.append(actionButton('В архив', () => archiveOrder(order), 'card-error'));
    } else {
      actions.append(actionButton('Восстановить', () => restoreOrder(order), 'card-error'));
      if (isAdmin()) actions.append(actionButton('Удалить окончательно', () => deleteOrder(order), 'card-error', 'danger'));
    }
  }
  resetNoteForm();
  renderNotes(notes);
  byId('note-form').hidden = !canEditOrders() || order.archived;
  if (!byId('order-card').open) byId('order-card').showModal();
}

async function archiveOrder(order) {
  if (!confirm('Переместить заказ ' + order.externalId + ' в архив?')) return;
  await api('/orders/' + order.id, {method: 'DELETE'});
  byId('order-card').close();
  await loadOrders();
  showText('message', 'Заказ перемещён в архив.');
}

async function restoreOrder(order) {
  await api('/orders/' + order.id + '/restore', {method: 'POST'});
  byId('order-card').close();
  await loadOrders();
  showText('message', 'Заказ восстановлен.');
}

async function deleteOrder(order) {
  if (!confirm('Удалить заказ ' + order.externalId + ' и его заметки окончательно? Восстановление невозможно.')) return;
  await api('/orders/' + order.id + '/permanent', {
    method: 'DELETE',
    headers: {'X-Confirm-Delete': 'PERMANENTLY_DELETE'}
  });
  byId('order-card').close();
  await loadOrders();
  showText('message', 'Заказ окончательно удалён.');
}

function resetNoteForm() {
  orders.editingNote = null;
  byId('note-form').reset();
  byId('note-form-title').textContent = 'Добавить заметку';
  byId('cancel-note-edit').hidden = true;
  clearError('note-error');
}

function renderNotes(notes) {
  const list = byId('notes-list');
  list.replaceChildren();
  if (notes.length === 0) list.append(element('p', 'Заметок пока нет.'));
  for (const note of notes) {
    const item = element('div', '', 'note');
    let heading = note.authorName + ' — ' + dateTime(note.createdAt);
    if (note.pinned) heading += ' (закреплена)';
    item.append(element('p', heading), element('p', note.body, 'note-text'));
    if (note.updatedAt !== note.createdAt) item.append(element('p', 'Изменена: ' + dateTime(note.updatedAt), 'hint'));
    if (canEditOrders() && !orders.current.archived && (isAdmin() || note.authorId === app.user.id)) {
      const actions = element('div', '', 'actions');
      actions.append(actionButton('Изменить заметку', () => editNote(note), 'note-error'));
      actions.append(actionButton('Удалить заметку', () => deleteNote(note), 'card-error', 'danger'));
      item.append(actions);
    }
    list.append(item);
  }
}

function editNote(note) {
  orders.editingNote = note;
  const form = byId('note-form');
  form.elements.body.value = note.body;
  form.elements.pinned.checked = note.pinned;
  byId('note-form-title').textContent = 'Изменить заметку';
  byId('cancel-note-edit').hidden = false;
  clearError('note-error');
  form.elements.body.focus();
}

async function saveNote(form) {
  const body = {body: form.elements.body.value.trim(), pinned: form.elements.pinned.checked};
  let path = '/orders/' + orders.current.id + '/notes';
  let method = 'POST';
  if (orders.editingNote) {
    path += '/' + orders.editingNote.id;
    method = 'PUT';
    body.version = orders.editingNote.version;
  }
  await api(path, jsonRequest(method, body));
  resetNoteForm();
  const notes = await api('/orders/' + orders.current.id + '/notes');
  renderNotes(notes);
}

async function deleteNote(note) {
  if (!confirm('Удалить эту заметку?')) return;
  await api('/orders/' + orders.current.id + '/notes/' + note.id + '?version=' + note.version, {method: 'DELETE'});
  if (orders.editingNote && orders.editingNote.id === note.id) resetNoteForm();
  const notes = await api('/orders/' + orders.current.id + '/notes');
  renderNotes(notes);
}

function updateBulkFields() {
  const action = byId('bulk-action').value;
  const needsTag = action === 'ADD_TAG' || action === 'REMOVE_TAG';
  byId('bulk-status-field').hidden = action !== 'SET_STATUS';
  byId('bulk-tag-field').hidden = !needsTag;
  byId('bulk-form').elements.tag.required = needsTag;
}

async function applyBulk(form) {
  if (orders.selected.size === 0) throw new Error('Сначала выберите заказы в таблице.');
  const body = {ids: Array.from(orders.selected), action: form.elements.action.value};
  if (body.action === 'SET_STATUS') body.status = form.elements.status.value;
  if (body.action === 'ADD_TAG' || body.action === 'REMOVE_TAG') body.tag = form.elements.tag.value.trim();
  if (body.action === 'ARCHIVE' && !confirm('Архивировать выбранные заказы: ' + body.ids.length + '?')) return;
  const result = await api('/orders/bulk', jsonRequest('POST', body));
  let message = 'Обработано успешно: ' + result.succeeded + ' из ' + result.requested + '.';
  for (const failure of result.failures) message += '\n' + failure.id + ': ' + failure.message;
  showText('bulk-result', message, result.failures.length > 0);
  await loadOrders();
}

async function exportOrders() {
  const response = await api('/orders/export?' + new URLSearchParams({q: orders.query}));
  const url = URL.createObjectURL(await response.blob());
  const link = element('a');
  link.href = url;
  link.download = 'design-studio-orders.csv';
  document.body.append(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function clearImportPreview() {
  orders.importRequest++;
  orders.importFile = null;
  orders.importMode = null;
  byId('apply-import').disabled = true;
  clearError('import-result');
  clearError('import-error');
  byId('import-issues').hidden = true;
  byId('import-issues-body').replaceChildren();
}

function renderImportIssues(issues) {
  const body = byId('import-issues-body');
  body.replaceChildren();
  for (const issue of issues) tableRow(body, [issue.row, issue.field, issue.message]);
  byId('import-issues').hidden = issues.length === 0;
}

async function previewImport(form) {
  clearImportPreview();
  const request = orders.importRequest;
  const file = form.elements.file.files[0];
  const mode = form.elements.mode.value;
  if (!file) throw new Error('Выберите CSV-файл.');
  if (file.size > 5 * 1024 * 1024) throw new Error('Файл должен быть не больше 5 МБ.');
  const body = new FormData();
  body.append('file', file);
  const result = await api('/orders/import/preview?mode=' + mode, {method: 'POST', body: body});
  if (request !== orders.importRequest) return;
  orders.importFile = file;
  orders.importMode = mode;
  showText('import-result', 'Проверено строк: ' + result.totalRows + '. Корректных: ' + result.validRows
    + '. С ошибками: ' + result.invalidRows + '. При применении будут сохранены только корректные строки.');
  renderImportIssues(result.issues);
  byId('apply-import').disabled = result.validRows === 0;
}

async function applyImport() {
  const form = byId('import-form');
  if (!orders.importFile || orders.importFile !== form.elements.file.files[0] || orders.importMode !== form.elements.mode.value) {
    throw new Error('Сначала проверьте выбранный файл.');
  }
  const body = new FormData();
  body.append('file', orders.importFile);
  byId('apply-import').disabled = true;
  const result = await api('/orders/import/apply?mode=' + orders.importMode, {method: 'POST', body: body});
  orders.importFile = null;
  showText('import-result', 'Импорт завершён. Создано: ' + result.created + '. Обновлено: '
    + result.updated + '. Пропущено: ' + result.skipped + '.');
  renderImportIssues(result.issues);
  await loadOrders();
}

function initOrders() {
  bindForm('order-filters', 'message', async () => {
    readOrderFilters();
    await loadOrders();
  });
  bindClick('reset-filters', async () => {
    byId('order-filters').reset();
    readOrderFilters();
    await loadOrders();
  });
  bindClick('orders-prev', async () => { orders.page--; await loadOrders(); });
  bindClick('orders-next', async () => { orders.page++; await loadOrders(); });
  bindClick('add-order', () => openOrderForm());
  bindForm('order-form', 'order-error', saveOrder);
  bindForm('note-form', 'note-error', saveNote);
  bindClick('cancel-note-edit', resetNoteForm);
  byId('select-all-orders').addEventListener('change', event => {
    orders.selected.clear();
    if (event.target.checked) for (const order of orders.rows) orders.selected.add(order.id);
    for (const checkbox of byId('orders-body').querySelectorAll('input[type="checkbox"]')) {
      checkbox.checked = event.target.checked;
    }
    updateSelectedCount();
  });
  byId('bulk-action').addEventListener('change', updateBulkFields);
  bindForm('bulk-form', 'bulk-error', applyBulk);
  bindClick('export-orders', exportOrders);
  bindClick('open-import', () => {
    byId('import-form').reset();
    clearImportPreview();
    byId('import-dialog').showModal();
  });
  byId('import-form').elements.file.addEventListener('change', clearImportPreview);
  byId('import-form').elements.mode.addEventListener('change', clearImportPreview);
  bindForm('import-form', 'import-error', previewImport);
  bindClick('apply-import', applyImport, 'import-error');
}
