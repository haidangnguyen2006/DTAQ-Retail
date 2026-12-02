// Dựng thư viện ảnh giao diện DTAQ và nối duy nhất luồng bán hàng UC003.

const SALES_GROUP = 'UC003 – Bán hàng';
const GROUP_ORDER = [SALES_GROUP, 'Trạng thái bán hàng', 'Xác thực', 'Quản lý', 'Nhân viên bán hàng', 'Hộp thoại'];
const COLUMNS = 5;
const GAP = 160;
const PADDING = 120;

figma.showUI(__html__, { width: 400, height: 360, themeColors: true });

let spec;
let page;
let previousPage;
const frames = new Map();
const placements = new Map();

figma.ui.onmessage = async (msg) => {
  try {
    if (msg.type === 'begin') {
      await begin(msg.spec);
      figma.ui.postMessage({ type: 'ack' });
    } else if (msg.type === 'screen') {
      addScreen(msg.id, msg.bytes);
      figma.ui.postMessage({ type: 'ack' });
    } else if (msg.type === 'finish') {
      const count = await finish();
      figma.notify('Đã dựng ' + frames.size + ' frame, 1 luồng bán hàng');
      figma.ui.postMessage({ type: 'done', frames: frames.size, links: count });
    } else if (msg.type === 'close') {
      await discardPartialImport();
      figma.closePlugin();
    }
  } catch (e) {
    await discardPartialImport();
    figma.ui.postMessage({ type: 'error', message: String((e && e.message) || e) });
  }
};

/** Tạo trang mới và các khu vực (section) theo nhóm; tính sẵn vị trí lưới cho từng màn hình. */
async function begin(data) {
  validateSpec(data);
  spec = data;
  frames.clear();
  placements.clear();
  previousPage = figma.currentPage;
  page = figma.createPage();
  page.name = 'DTAQ – Giao diện (' + new Date().toLocaleDateString('vi-VN') + ')';
  await figma.setCurrentPageAsync(page);

  const cellW = Math.max.apply(null, spec.screens.map((s) => s.width));
  const cellH = Math.max.apply(null, spec.screens.map((s) => s.height));
  const groups = [...new Set(GROUP_ORDER.concat(spec.screens.map((s) => s.group)))];
  let top = 0;
  for (const group of groups) {
    const items = spec.screens.filter((s) => s.group === group);
    if (items.length === 0) continue;
    const cols = Math.min(COLUMNS, items.length);
    const rows = Math.ceil(items.length / COLUMNS);
    const width = PADDING * 2 + cols * cellW + (cols - 1) * GAP;
    const height = PADDING * 2 + rows * cellH + (rows - 1) * GAP;
    let container = null;
    if (typeof figma.createSection === 'function') {
      container = figma.createSection();
      container.name = group;
      container.x = 0;
      container.y = top;
      container.resizeWithoutConstraints(width, height);
    }
    items.forEach((s, i) => {
      const x = PADDING + (i % COLUMNS) * (cellW + GAP);
      const y = PADDING + Math.floor(i / COLUMNS) * (cellH + GAP) + (container ? 0 : top);
      placements.set(s.id, { screen: s, container, x, y });
    });
    top += height + GAP;
  }
}

/** Giữ nguyên kích thước frame để các vùng bấm khớp với ảnh. */
function addScreen(id, bytes) {
  const placement = placements.get(id);
  if (!placement || frames.has(id)) throw new Error('Frame không hợp lệ hoặc bị trùng: ' + id);
  const { screen: s, container, x, y } = placement;
  const frame = figma.createFrame();
  frame.name = s.title + '  ·  ' + s.id;
  frame.resize(s.width, s.height);
  frame.clipsContent = true;
  frame.fills = [{ type: 'IMAGE', scaleMode: 'FILL', imageHash: figma.createImage(bytes).hash }];
  if (container) container.appendChild(frame);
  frame.x = x;
  frame.y = y;
  frames.set(s.id, frame);
}

/** Vùng bấm trong suốt nối tới màn hình đích; đặt điểm bắt đầu cho từng luồng. */
async function finish() {
  if (!page || frames.size !== spec.screens.length) throw new Error('Chưa nạp đủ tất cả ảnh.');
  const { start, processing, receipt } = spec.salesFlow;
  let links = 0;
  for (const s of spec.screens.filter((screen) => screen.group === SALES_GROUP)) {
    const frame = frames.get(s.id);
    for (const h of s.hotspots) {
      const dest = frames.get(h.target);
      const x = Math.max(0, h.x);
      const y = Math.max(0, h.y);
      const w = Math.min(s.width, h.x + h.w) - x;
      const hh = Math.min(s.height, h.y + h.h) - y;
      if (w < 4 || hh < 4) throw new Error('Vùng bấm nằm ngoài frame ' + s.id + ': ' + h.label);
      const hotspot = figma.createRectangle();
      hotspot.name = '↪ ' + h.label;
      hotspot.resize(w, hh);
      hotspot.x = x;
      hotspot.y = y;
      hotspot.fills = [];
      frame.appendChild(hotspot);
      await hotspot.setReactionsAsync([navigate(dest, { type: 'ON_CLICK' })]);
      links++;
    }
  }

  await frames.get(processing).setReactionsAsync([
    navigate(frames.get(receipt), { type: 'AFTER_TIMEOUT', timeout: 800 })
  ]);
  page.flowStartingPoints = [{ nodeId: frames.get(start).id, name: SALES_GROUP }];
  page.selection = [frames.get(start)];
  figma.viewport.scrollAndZoomIntoView(page.selection);
  page = null;
  return links + 1;
}

function navigate(destination, trigger) {
  return {
    trigger,
    actions: [{ type: 'NODE', destinationId: destination.id, navigation: 'NAVIGATE',
      transition: null, preserveScrollPosition: false }]
  };
}

function validateSpec(data) {
  const flow = data && data.salesFlow;
  const screens = data && data.screens;
  if (!flow || !Array.isArray(screens)) {
    throw new Error('Cần screens.json mới có luồng UC003. Hãy dùng thư mục screens đi kèm plugin.');
  }
  const ids = new Set();
  const sales = new Map();
  for (const screen of screens) {
    if (!screen || typeof screen.id !== 'string' || !screen.id || ids.has(screen.id)
        || !Number.isFinite(screen.width) || screen.width <= 0
        || !Number.isFinite(screen.height) || screen.height <= 0 || !Array.isArray(screen.hotspots)) {
      throw new Error('Có frame sai định dạng hoặc bị trùng ID.');
    }
    ids.add(screen.id);
    if (screen.group === SALES_GROUP) sales.set(screen.id, screen);
  }
  if (!sales.has(flow.start) || !sales.has(flow.processing) || !sales.has(flow.receipt)) {
    throw new Error('Thiếu frame bắt đầu, xử lý hoặc hóa đơn đã thanh toán của UC003.');
  }
  const visited = new Set();
  let id = flow.start;
  while (id !== flow.receipt) {
    const screen = sales.get(id);
    if (!screen || visited.has(id) || screen.hotspots.length !== (id === flow.processing ? 0 : 1)) {
      throw new Error('Luồng bán hàng phải đi theo một đường từ trang chủ đến hóa đơn đã thanh toán.');
    }
    visited.add(id);
    id = id === flow.processing ? flow.receipt : screen.hotspots[0].target;
  }
  const closing = sales.get(flow.receipt).hotspots;
  if (!visited.has(flow.processing) || visited.size + 1 !== sales.size
      || closing.length !== 1 || !visited.has(closing[0].target)) {
    throw new Error('Luồng bán hàng thiếu bước xử lý hoặc nút đóng hóa đơn.');
  }
}

async function discardPartialImport() {
  if (!page) return;
  const unfinished = page;
  page = null;
  await figma.setCurrentPageAsync(previousPage);
  unfinished.remove();
}
