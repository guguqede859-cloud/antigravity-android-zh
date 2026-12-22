#!/usr/bin/env node
/**
 * sync-windows-corpus.mjs
 *
 * Zero-dependency Node.js ESM script that syncs ONLY MIT-licensed source files
 * from `antigravity-cn-community/Antigravity-Chinese-Localization` (`master`):
 *   - LICENSE
 *   - package.json
 *   - src/dictionary.js
 *   - src/dom-translator.js
 *
 * NEVER downloads or touches `extracted/` or `app.asar.ready`.
 *
 * Generates:
 *   - app/src/main/assets/dict/windows-base-zh-CN.json
 *   - app/src/main/assets/dict/mobile-zh-CN.json
 *   - app/src/main/assets/dict/core-words.json
 *   - app/src/main/assets/dict/dynamic-rules.json
 *   - app/src/main/assets/dict/corpus-meta.json
 *   - THIRD_PARTY_LICENSES.md
 */

import { mkdir, writeFile } from 'node:fs/promises';
import { execFileSync } from 'node:child_process';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import vm from 'node:vm';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const PROJECT_ROOT = path.resolve(__dirname, '..');
const DICT_DIR = path.join(PROJECT_ROOT, 'app', 'src', 'main', 'assets', 'dict');

const UPSTREAM_REPO = 'antigravity-cn-community/Antigravity-Chinese-Localization';
const UPSTREAM_BRANCH = 'master';
const RAW_BASE = `https://raw.githubusercontent.com/${UPSTREAM_REPO}/${UPSTREAM_BRANCH}`;

const ALLOWED_UPSTREAM_FILES = Object.freeze([
  'LICENSE',
  'package.json',
  'src/dictionary.js',
  'src/dom-translator.js',
]);

// ============================================================================
// 1. Curated Exclusion List for core-words.json (short/ambiguous keywords)
// ============================================================================
const EXCLUDED_CORE_WORDS = new Set([
  'a', 'an', 'the', 'is', 'it', 'to', 'in', 'on', 'of', 'at', 'by', 'or', 'as',
  'be', 'do', 'go', 'no', 'so', 'up', 'log', 'var', 'let', 'int', 'str', 'def',
  'fn', 'id', 'ip', 'ui', 'ok', 'px', 'dp', 'sp', 'set', 'get', 'put', 'add',
  'new', 'try', 'for', 'if', 'else', 'and', 'not', 'but', 'use',
]);

// ============================================================================
// 2. Curated Android & Developer UI Core Words (~350+ safe lowercase words)
//    Merged with upstream coreWords (118 entries), then filtered by EXCLUDED_CORE_WORDS.
// ============================================================================
const CURATED_ANDROID_CORE_WORDS = {
  // Devices, remote & connectivity
  remote: '远程',
  mobile: '移动端',
  device: '设备',
  devices: '设备',
  computer: '电脑',
  computers: '电脑',
  machine: '电脑',
  machines: '电脑',
  phone: '手机',
  tablet: '平板',
  desktop: '桌面端',
  laptop: '笔记本',
  server: '服务器',
  servers: '服务器',
  host: '主机',
  client: '客户端',
  connected: '已连接',
  connecting: '正在连接',
  disconnected: '已断开',
  disconnecting: '正在断开',
  reconnecting: '正在重连',
  connect: '连接',
  disconnect: '断开',
  reconnect: '重连',
  direct: '直连',
  relayed: '中继',
  relay: '中继',
  standby: '待机',
  available: '可用',
  unavailable: '不可用',
  online: '在线',
  offline: '离线',
  unreachable: '无法访问',
  locked: '已锁定',
  unlocked: '已解锁',
  lock: '锁定',
  unlock: '解锁',
  pair: '配对',
  paired: '已配对',
  pairing: '正在配对',
  unpair: '取消配对',
  unpaired: '未配对',
  scan: '扫描',
  scanning: '正在扫描',
  camera: '相机',
  network: '网络',
  wifi: 'Wi-Fi',
  cellular: '移动网络',
  proxy: '代理',
  tunnel: '隧道',
  port: '端口',
  endpoint: '端点',

  // Permissions, approvals & decisions (strict polarity)
  approve: '批准',
  approved: '已批准',
  approval: '批准',
  approvals: '批准',
  deny: '拒绝',
  denied: '已拒绝',
  reject: '拒绝',
  rejected: '已拒绝',
  decline: '拒绝',
  declined: '已拒绝',
  accept: '接受',
  accepted: '已接受',
  allow: '允许',
  allowed: '已允许',
  disallow: '禁止',
  block: '阻止',
  blocked: '已阻止',
  unblock: '解除阻止',
  grant: '授予',
  granted: '已授予',
  revoke: '撤销',
  revoked: '已撤销',
  once: '一次',
  always: '始终',
  never: '从不',
  permission: '权限',
  permissions: '权限',
  biometric: '生物识别',
  biometrics: '生物识别',
  fingerprint: '指纹',
  passkey: '通行密钥',
  password: '密码',
  authentication: '身份验证',
  authenticate: '验证身份',
  authenticated: '已验证',
  verify: '验证',
  verified: '已验证',
  security: '安全',
  safety: '安全',
  privacy: '隐私',
  trusted: '受信任',
  untrusted: '不受信任',
  encrypted: '已加密',
  protected: '受保护',

  // Review, diff, code & git
  review: '审查',
  reviews: '审查',
  reviewing: '正在审查',
  reviewed: '已审查',
  change: '更改',
  changes: '更改',
  changed: '已更改',
  unchanged: '未更改',
  diff: '差异',
  diffs: '差异',
  preview: '预览',
  code: '代码',
  codebase: '代码库',
  plan: '计划',
  plans: '计划',
  planning: '正在规划',
  repository: '仓库',
  repositories: '仓库',
  branch: '分支',
  branches: '分支',
  worktree: '工作树',
  worktrees: '工作树',
  commit: '提交',
  commits: '提交',
  committed: '已提交',
  merge: '合并',
  merged: '已合并',
  rebase: '变基',
  push: '推送',
  pull: '拉取',
  fetch: '获取',
  checkout: '检出',
  stash: '暂存',
  staged: '已暂存',
  unstaged: '未暂存',
  untracked: '未跟踪',
  modified: '已修改',
  added: '已新增',
  deleted: '已删除',
  renamed: '已重命名',
  conflict: '冲突',
  conflicts: '冲突',
  resolved: '已解决',
  unresolved: '未解决',
  additions: '新增',
  deletions: '删除',
  revert: '还原',
  reverted: '已还原',
  discard: '丢弃',
  compare: '对比',
  inspect: '检查',
  debug: '调试',
  debugging: '调试中',
  build: '构建',
  building: '正在构建',
  compile: '编译',
  test: '测试',
  tests: '测试',
  testing: '正在测试',
  deploy: '部署',
  deployed: '已部署',
  publish: '发布',
  published: '已发布',
  fork: '派生',
  forked: '已派生',
  refactor: '重构',

  // Runs, tasks, agents & workspaces
  run: '任务',
  runs: '任务',
  ran: '已运行',
  running: '运行中',
  task: '任务',
  tasks: '任务',
  agent: '智能体',
  agents: '智能体',
  subagent: '子智能体',
  subagents: '子智能体',
  cloud: '云端',
  local: '本地',
  sandbox: '沙盒',
  container: '容器',
  environment: '环境',
  environments: '环境',
  workspace: '工作区',
  workspaces: '工作区',
  project: '项目',
  projects: '项目',
  plugin: '插件',
  plugins: '插件',
  skill: '技能',
  skills: '技能',
  workflow: '工作流',
  workflows: '工作流',
  automation: '自动化',
  automations: '自动化',
  extension: '扩展',
  extensions: '扩展',
  integration: '集成',
  integrations: '集成',
  connector: '连接器',
  connectors: '连接器',
  prompt: '提示词',
  prompts: '提示词',
  instructions: '指令',
  rule: '规则',
  rules: '规则',
  policy: '策略',
  policies: '策略',
  tool: '工具',
  tools: '工具',
  command: '命令',
  commands: '命令',
  terminal: '终端',
  console: '控制台',
  shell: '终端',
  output: '输出',
  input: '输入',
  artifact: '产出物',
  artifacts: '产出物',
  attachment: '附件',
  attachments: '附件',
  resource: '资源',
  resources: '资源',
  context: '上下文',
  memory: '记忆',
  conversation: '对话',
  conversations: '对话',
  chat: '对话',
  chats: '对话',
  thread: '会话',
  threads: '会话',
  session: '会话',
  sessions: '会话',
  message: '消息',
  messages: '消息',
  comment: '评论',
  comments: '评论',
  mention: '提及',
  mentions: '提及',
  step: '步骤',
  steps: '步骤',
  turn: '轮次',
  turns: '轮次',
  action: '操作',
  actions: '操作',
  trigger: '触发器',
  triggers: '触发器',
  schedule: '定时任务',
  schedules: '定时任务',
  scheduled: '已排程',
  cron: '定时任务',
  timer: '定时器',
  timers: '定时器',
  reminder: '提醒',
  reminders: '提醒',

  // Voice, notifications & mobile UX
  voice: '语音',
  dictation: '语音听写',
  dictate: '听写',
  microphone: '麦克风',
  speaker: '扬声器',
  audio: '音频',
  sound: '声音',
  sounds: '声音',
  volume: '音量',
  recording: '正在录音',
  listening: '正在聆听',
  transcribing: '正在转写',
  notification: '通知',
  notifications: '通知',
  alert: '提醒',
  alerts: '提醒',
  banner: '横幅',
  badge: '角标',
  bubble: '气泡',
  bubbles: '气泡',
  floating: '悬浮',
  overlay: '悬浮层',
  widget: '微件',
  widgets: '微件',
  shortcut: '快捷方式',
  shortcuts: '快捷方式',
  gesture: '手势',
  gestures: '手势',
  haptic: '触感',
  vibration: '振动',
  accessibility: '无障碍',
  screen: '屏幕',
  display: '显示',
  brightness: '亮度',
  battery: '电池',
  optimization: '优化',
  storage: '存储',
  cache: '缓存',
  clipboard: '剪贴板',
  screenshot: '截图',
  photo: '照片',
  photos: '照片',
  image: '图片',
  images: '图片',
  gallery: '相册',
  video: '视频',
  videos: '视频',
  media: '媒体',
  browser: '浏览器',
  webview: '网页视图',
  keyboard: '键盘',

  // Settings, account, billing & plans
  settings: '设置',
  setting: '设置',
  preferences: '偏好设置',
  account: '账号',
  accounts: '账号',
  profile: '个人资料',
  profiles: '配置文件',
  sign: '登录',
  signin: '登录',
  signout: '退出登录',
  login: '登录',
  logout: '退出登录',
  user: '用户',
  users: '用户',
  member: '成员',
  members: '成员',
  owner: '所有者',
  admin: '管理员',
  organization: '组织',
  team: '团队',
  personal: '个人',
  private: '私密',
  public: '公开',
  shared: '共享',
  billing: '账单',
  subscription: '订阅',
  quota: '配额',
  usage: '用量',
  limit: '限额',
  limits: '限额',
  credit: '点数',
  credits: '点数',
  upgrade: '升级',
  downgrade: '降级',
  license: '许可证',
  licenses: '许可证',
  terms: '条款',
  feedback: '反馈',
  support: '支持',
  help: '帮助',
  about: '关于',
  documentation: '文档',
  diagnostics: '诊断',
  telemetry: '遥测',
  analytics: '分析',
  performance: '性能',

  // Appearance, modes, effort & options
  theme: '主题',
  themes: '主题',
  appearance: '外观',
  dark: '深色',
  light: '浅色',
  system: '系统',
  color: '颜色',
  colors: '颜色',
  font: '字体',
  fonts: '字体',
  layout: '布局',
  language: '语言',
  languages: '语言',
  region: '地区',
  timezone: '时区',
  auto: '自动',
  automatic: '自动',
  manual: '手动',
  turbo: '极速自动',
  low: '低',
  medium: '中',
  high: '高',
  extra: '超高',
  max: '极限',
  minimal: '极简',
  standard: '标准',
  balanced: '均衡',
  fast: '快速',
  deep: '深度',
  default: '默认',
  custom: '自定义',
  recommended: '推荐',
  optional: '可选',
  required: '必填',
  experimental: '实验性',
  general: '通用',
  advanced: '高级',
  developer: '开发者',
  model: '模型',
  models: '模型',
  effort: '思考强度',
  thinking: '思考中',
  reasoning: '推理',
  capability: '能力',
  capabilities: '能力',
  knowledge: '知识',
  software: '软件',
  engineering: '工程',

  // Live control & navigation actions
  watch: '观看',
  watching: '正在观看',
  live: '实时',
  control: '控制',
  controlling: '正在控制',
  continue: '继续',
  cancel: '取消',
  canceled: '已取消',
  cancelled: '已取消',
  confirm: '确认',
  confirmed: '已确认',
  save: '保存',
  saved: '已保存',
  unsaved: '未保存',
  done: '完成',
  close: '关闭',
  closed: '已关闭',
  next: '下一步',
  previous: '上一步',
  back: '返回',
  forward: '前进',
  skip: '跳过',
  retry: '重试',
  refresh: '刷新',
  reload: '重新加载',
  update: '更新',
  updated: '已更新',
  updating: '正在更新',
  install: '安装',
  installed: '已安装',
  installing: '正在安装',
  uninstall: '卸载',
  enable: '启用',
  enabled: '已启用',
  disable: '停用',
  disabled: '已停用',
  open: '打开',
  opened: '已打开',
  view: '查看',
  show: '显示',
  hide: '隐藏',
  visible: '可见',
  hidden: '已隐藏',
  expand: '展开',
  expanded: '已展开',
  collapse: '折叠',
  collapsed: '已折叠',
  more: '更多',
  less: '收起',
  all: '全部',
  none: '无',
  empty: '空',
  share: '分享',
  copy: '复制',
  copied: '已复制',
  paste: '粘贴',
  delete: '删除',
  remove: '移除',
  removed: '已移除',
  archive: '归档',
  archived: '已归档',
  unarchive: '取消归档',
  pin: '置顶',
  pinned: '已置顶',
  unpin: '取消置顶',
  filter: '筛选',
  filters: '筛选',
  search: '搜索',
  searching: '正在搜索',
  find: '查找',
  sort: '排序',
  create: '创建',
  created: '已创建',
  edit: '编辑',
  editing: '正在编辑',
  rename: '重命名',
  duplicate: '复制副本',
  move: '移动',
  select: '选择',
  selected: '已选择',
  clear: '清除',
  reset: '重置',
  undo: '撤销',
  redo: '重做',
  apply: '应用',
  applied: '已应用',
  submit: '提交',
  submitted: '已提交',
  send: '发送',
  sent: '已发送',
  reply: '回复',
  start: '启动',
  started: '已启动',
  stop: '停止',
  stopped: '已停止',
  pause: '暂停',
  paused: '已暂停',
  resume: '恢复',
  resumed: '已恢复',
  restart: '重启',
  finish: '完成',
  finished: '已完成',
  complete: '完成',
  completed: '已完成',
  dismiss: '忽略',
  download: '下载',
  downloading: '正在下载',
  downloaded: '已下载',
  upload: '上传',
  uploading: '正在上传',
  uploaded: '已上传',
  export: '导出',
  import: '导入',
  sync: '同步',
  syncing: '正在同步',
  synced: '已同步',
  attach: '附加',
  detach: '移除',
  switch: '切换',
  toggle: '切换',
  manage: '管理',
  configure: '配置',
  customize: '自定义',
  restore: '恢复',
  restored: '已恢复',
  backup: '备份',
  backups: '备份',
  snapshot: '快照',
  snapshots: '快照',
  report: '报告',
  learn: '了解',
  explore: '探索',
  browse: '浏览',
  generate: '生成',
  generating: '正在生成',
  generated: '已生成',
  analyze: '分析',
  analyzing: '正在分析',
  analyzed: '已分析',
  summarize: '总结',
  translate: '翻译',
  translated: '已翻译',
  mute: '静音',
  muted: '已静音',
  unmute: '取消静音',
  star: '星标',
  starred: '已加星标',
  bookmark: '书签',
  bookmarks: '书签',
  favorite: '收藏',
  favorites: '收藏',
  execute: '执行',
  executing: '正在执行',
  execution: '执行',
  quit: '退出',
  exit: '退出',

  // Statuses, metadata & time
  loading: '加载中',
  pending: '等待中',
  waiting: '等待中',
  queued: '排队中',
  processing: '处理中',
  working: '处理中',
  ready: '就绪',
  active: '活跃',
  inactive: '未启用',
  idle: '空闲',
  busy: '忙碌',
  failed: '已失败',
  failure: '失败',
  success: '成功',
  succeeded: '已成功',
  passed: '已通过',
  error: '错误',
  errors: '错误',
  warning: '警告',
  warnings: '警告',
  info: '信息',
  notice: '提示',
  tip: '提示',
  tips: '提示',
  hint: '提示',
  status: '状态',
  progress: '进度',
  summary: '摘要',
  details: '详情',
  overview: '概览',
  history: '历史记录',
  timeline: '时间线',
  activity: '活动',
  inbox: '收件箱',
  home: '首页',
  library: '资料库',
  dashboard: '仪表板',
  recent: '最近',
  recently: '最近',
  today: '今天',
  yesterday: '昨天',
  tomorrow: '明天',
  earlier: '更早',
  older: '更早',
  second: '秒',
  seconds: '秒',
  minute: '分钟',
  minutes: '分钟',
  hour: '小时',
  hours: '小时',
  day: '天',
  days: '天',
  week: '周',
  weeks: '周',
  month: '个月',
  months: '个月',
  year: '年',
  years: '年',
  ago: '前',
  duration: '时长',
  elapsed: '已用时',
  remaining: '剩余',
  expired: '已过期',
  timeout: '超时',
  valid: '有效',
  invalid: '无效',
  missing: '缺失',
  unknown: '未知',
  unsupported: '不支持',
  unread: '未读',
  draft: '草稿',
  drafts: '草稿',

  // Files, UI containers & general nouns
  file: '文件',
  files: '文件',
  folder: '文件夹',
  folders: '文件夹',
  directory: '目录',
  directories: '目录',
  document: '文档',
  documents: '文档',
  note: '笔记',
  notes: '笔记',
  logs: '日志',
  data: '数据',
  database: '数据库',
  token: '令牌',
  tokens: '令牌',
  credential: '凭据',
  credentials: '凭据',
  secret: '密钥',
  secrets: '密钥',
  link: '链接',
  links: '链接',
  domain: '域名',
  domains: '域名',
  path: '路径',
  location: '位置',
  address: '地址',
  name: '名称',
  title: '标题',
  subtitle: '副标题',
  description: '描述',
  category: '分类',
  type: '类型',
  version: '版本',
  release: '版本',
  changelog: '更新日志',
  count: '数量',
  total: '总计',
  source: '来源',
  target: '目标',
  global: '全局',
  background: '后台',
  foreground: '前台',
  parent: '父级',
  child: '子级',
  original: '原始',
  current: '当前',
  latest: '最新',
  outdated: '已过期',
  window: '窗口',
  tab: '标签页',
  tabs: '标签页',
  panel: '面板',
  palette: '面板',
  sidebar: '侧边栏',
  menu: '菜单',
  dialog: '对话框',
  popup: '弹窗',
  list: '列表',
  grid: '网格',
  table: '表格',
  chart: '图表',
  card: '卡片',
  cards: '卡片',
  button: '按钮',
  icon: '图标',
  avatar: '头像',
  tag: '标签',
  tags: '标签',
  label: '标签',
  labels: '标签',
  inherit: '继承',
  inherits: '继承',
  wsl: 'WSL',
  distro: '发行版',
  distros: '发行版',
};

// ============================================================================
// 3. Curated Android Mobile Dictionary (mobile-zh-CN.json, 450+ entries)
//    Specifically tailored to official Google Antigravity Android
//    (com.google.android.apps.antigravity) + full-English UI localization.
// ============================================================================
const MOBILE_ZH_CN = {
  // ---- Core Antigravity Android UI & Option Names (Full Chinese) ----
  'Request Review': '请求审核',
  'Request review': '请求审核',
  'Always Request Review': '始终请求审核',
  'Always request review': '始终请求审核',
  'Turbo': '极速自动',
  'Turbo Mode': '极速自动模式',
  'Turbo mode': '极速自动模式',
  'Auto': '自动',
  'Auto Mode': '自动模式',
  'Auto mode': '自动模式',
  'Auto-approve': '自动批准',
  'Auto-approve commands': '自动批准命令',
  'Auto-accept': '自动接受',
  'Auto-run': '自动运行',
  'Needs you': '需要处理',
  'Needs You': '需要处理',
  'Needs attention': '需要关注',
  'Needs Attention': '需要关注',
  'Needs approval': '需要批准',
  'Needs Approval': '需要批准',
  'Needs input': '需要输入',
  'Needs Input': '需要输入',
  'Needs review': '需要审查',
  'Needs Review': '需要审查',
  'Finished runs': '已完成任务',
  'Finished Runs': '已完成任务',
  'Active runs': '运行中任务',
  'Active Runs': '运行中任务',
  'Recent runs': '最近任务',
  'Recent Runs': '最近任务',
  'All runs': '全部任务',
  'All Runs': '全部任务',
  'My runs': '我的任务',
  'My Runs': '我的任务',
  'Scheduled runs': '定时任务',
  'Scheduled Runs': '定时任务',
  'Background runs': '后台任务',
  'Background Runs': '后台任务',
  'Paused runs': '已暂停任务',
  'Failed runs': '失败任务',
  'Archived runs': '已归档任务',
  'Pinned runs': '已置顶任务',
  'No active runs': '暂无运行中的任务',
  'No finished runs': '暂无已完成任务',
  'No recent runs': '暂无最近任务',
  'No runs yet': '暂无任务',

  // ---- Devices, Computers, Machines & Connection States ----
  'All devices': '全部设备',
  'All Devices': '全部设备',
  'This device': '此设备',
  'This Device': '此设备',
  'Other devices': '其他设备',
  'Other Devices': '其他设备',
  'My devices': '我的设备',
  'My Devices': '我的设备',
  'Paired devices': '已配对设备',
  'Paired Devices': '已配对设备',
  'Connected devices': '已连接设备',
  'Connected Devices': '已连接设备',
  'Remote': '远程代理',
  'Remote Agents': '远程代理',
  'Remote agents': '远程代理',
  'Remote Agent': '远程代理',
  'Remote agent': '远程代理',
  'Remote Control': '远程控制',
  'Remote control': '远程控制',
  'Remote Access': '远程访问',
  'Remote access': '远程访问',
  'Remote Sessions': '远程会话',
  'Remote sessions': '远程会话',
  'Remote Desktop': '远程桌面',
  'Remote Execution': '远程执行',
  'Remote Machines': '远程电脑',
  'Remote machines': '远程电脑',
  'Connect a Computer…': '连接电脑…',
  'Connect a Computer...': '连接电脑…',
  'Connect a computer…': '连接电脑…',
  'Connect a computer...': '连接电脑…',
  'Connect a Computer': '连接电脑',
  'Connect a computer': '连接电脑',
  'Connect Computer': '连接电脑',
  'Connect computer': '连接电脑',
  'Connect a device': '连接设备',
  'Connect device': '连接设备',
  'Connect machine': '连接电脑',
  'Connect a machine': '连接电脑',
  'Connected machines': '已连接电脑',
  'Connected Machines': '已连接电脑',
  'No connected machines': '暂无已连接电脑',
  'Manage machines': '管理电脑',
  'Manage Machines': '管理电脑',
  'Machine settings': '电脑设置',
  'Machine Settings': '电脑设置',
  'Machine details': '电脑详情',
  'Remove machine': '移除电脑',
  'Remove computer': '移除电脑',
  'Remove device': '移除设备',
  'Rename machine': '重命名电脑',
  'Rename computer': '重命名电脑',
  'Unpair machine': '取消配对电脑',
  'Unpair computer': '取消配对电脑',
  'Unpair device': '取消配对设备',
  'Pair a computer': '配对电脑',
  'Pair computer': '配对电脑',
  'Pair a device': '配对设备',
  'Pair with QR code': '扫码配对',
  'Scan QR code': '扫描二维码',
  'Scan QR Code': '扫描二维码',
  'Enter pairing code': '输入配对码',
  'Enter 10-digit code': '输入 10 位配对码',
  'Enter code manually': '手动输入配对码',
  'Pairing code': '配对码',
  'Pairing Code': '配对码',
  'Pairing…': '正在配对…',
  'Pairing...': '正在配对…',
  'Paired': '已配对',
  'Pair': '配对',
  'Unpair': '取消配对',
  'Unpairing…': '正在取消配对…',
  'Connected · Direct': '已连接 · 局域网直连',
  'Connected · Relayed': '已连接 · 远程中继',
  'Connected · Direct on your local network': '已连接 · 局域网直连',
  'Connected · Relayed remotely': '已连接 · 远程中继',
  'Direct on your local network': '局域网直连',
  'Relayed remotely': '远程中继',
  'Direct connection': '局域网直连',
  'Relayed connection': '远程中继连接',
  'Connected': '已连接',
  'Connecting': '正在连接',
  'Connecting…': '正在连接…',
  'Connecting...': '正在连接…',
  'Reconnecting': '正在重新连接',
  'Reconnecting…': '正在重新连接…',
  'Reconnecting...': '正在重新连接…',
  'Disconnected': '已断开连接',
  'Disconnecting…': '正在断开连接…',
  'Available on standby': '可用（待机中）',
  'Available on Standby': '可用（待机中）',
  'On standby': '待机中',
  'Standby': '待机',
  'Available': '可用',
  'Unavailable': '不可用',
  'Online': '在线',
  'Offline': '离线',
  'Locked': '已锁定',
  'Unlocked': '已解锁',
  'Sleeping': '休眠中',
  'Awake': '已唤醒',
  'Wake computer': '唤醒电脑',
  'Unreachable': '无法连接',
  'Busy': '忙碌',
  'Idle': '空闲',

  // ---- Composer, Starting Runs & Prompting ----
  'Ask anything, or start a run': '随便问点什么，或启动新任务',
  'Ask anything, or start a run…': '随便问点什么，或启动新任务…',
  'Ask anything, or start a run...': '随便问点什么，或启动新任务…',
  'Ask anything': '随便问点什么',
  'Ask anything…': '随便问点什么…',
  'Ask anything...': '随便问点什么…',
  'Ask Antigravity': '询问 Antigravity',
  'Ask Antigravity…': '询问 Antigravity…',
  'Ask Antigravity...': '询问 Antigravity…',
  'Ask a follow-up': '继续追问',
  'Ask a follow-up…': '继续追问…',
  'Ask a follow-up...': '继续追问…',
  'Reply…': '回复…',
  'Reply...': '回复…',
  'Message Antigravity': '给 Antigravity 发消息',
  'Message…': '输入消息…',
  'Type a message…': '输入消息…',
  'Type a message...': '输入消息…',
  'Start a run': '启动任务',
  'Start a Run': '启动任务',
  'Start a new run': '启动新任务',
  'Start Run': '启动任务',
  'Start run': '启动任务',
  'New run': '新建任务',
  'New Run': '新建任务',
  'Voice run': '语音任务',
  'Voice Run': '语音任务',
  'Quick run': '快速任务',
  'Quick Run': '快速任务',
  'Stop run': '停止任务',
  'Stop Run': '停止任务',
  'Cancel run': '取消任务',
  'Cancel Run': '取消任务',
  'Pause run': '暂停任务',
  'Resume run': '恢复任务',
  'Restart run': '重新运行任务',
  'Retry run': '重试任务',
  'Delete run': '删除任务',
  'Archive run': '归档任务',
  'Unarchive run': '取消归档任务',
  'Share run': '分享任务',
  'Rename run': '重命名任务',
  'Pin run': '置顶任务',
  'Unpin run': '取消置顶任务',
  'Run details': '任务详情',
  'Run history': '任务历史',
  'Run summary': '任务摘要',
  'Run output': '任务输出',
  'Run logs': '任务日志',
  'New conversation': '新建对话',
  'New chat': '新建对话',
  'New task': '新建任务',
  'New agent': '新建智能体',

  // ---- Projects & Workspaces ----
  'No project': '无项目',
  'No Project': '无项目',
  'Empty project': '空项目',
  'Empty Project': '空项目',
  'All projects': '全部项目',
  'All Projects': '全部项目',
  'New project': '新建项目',
  'New Project': '新建项目',
  'Create project': '创建项目',
  'Create Project': '创建项目',
  'Select project': '选择项目',
  'Select a project': '选择项目',
  'Switch project': '切换项目',
  'Project settings': '项目设置',
  'Project Settings': '项目设置',
  'Project resources': '项目资源',
  'Project Resources': '项目资源',
  'Project files': '项目文件',
  'Project details': '项目详情',
  'Delete project': '删除项目',
  'Archive project': '归档项目',
  'Rename project': '重命名项目',
  'No projects yet': '暂无项目',
  'Workspace': '工作区',
  'Workspaces': '工作区',
  'Open workspace': '打开工作区',
  'Open Workspace': '打开工作区',
  'Switch workspace': '切换工作区',
  'Workspace settings': '工作区设置',
  'No workspace': '无工作区',

  // ---- Plugins, Skills & Integrations ----
  'Manage plugins': '管理插件',
  'Manage Plugins': '管理插件',
  'Plugins': '插件',
  'Plugin': '插件',
  'Connected plugins': '已连接插件',
  'Available plugins': '可用插件',
  'Plugin settings': '插件设置',
  'Needs reconnect': '需要重新连接',
  'Needs Reconnect': '需要重新连接',
  'Reconnect': '重新连接',
  'Reconnect plugin': '重新连接插件',
  'Connect plugin': '连接插件',
  'Disconnect plugin': '断开插件',
  'Install plugin': '安装插件',
  'Uninstall plugin': '卸载插件',
  'Enable plugin': '启用插件',
  'Disable plugin': '停用插件',
  'No plugins connected': '未连接插件',
  'Add plugin': '添加插件',
  'Browse plugins': '浏览插件',
  'Skills': '技能',
  'Manage skills': '管理技能',
  'Workflows': '工作流',
  'Automations': '自动化',
  'Schedules': '定时任务',
  'Rules': '规则',
  'MCP Servers': 'MCP 服务器',
  'MCP servers': 'MCP 服务器',

  // ---- Authentication, Biometrics & Privacy ----
  'Require authentication': '需要身份验证',
  'Require Authentication': '需要身份验证',
  'Biometric lock': '生物识别锁定',
  'Biometric Lock': '生物识别锁定',
  'Biometric authentication': '生物识别验证',
  'Use biometrics': '使用生物识别',
  'Unlock with biometrics': '使用生物识别解锁',
  'Fingerprint': '指纹',
  'Face unlock': '人脸解锁',
  'Screen lock': '屏幕锁',
  'App lock': '应用锁',
  'App Lock': '应用锁',
  'Lock app': '锁定应用',
  'Require unlock': '需要解锁',
  'Verify your identity': '验证您的身份',
  'Verify identity': '验证身份',
  'Authentication required': '需要身份验证',
  'Authentication failed': '身份验证失败',
  'Unlock Antigravity': '解锁 Antigravity',
  'Privacy': '隐私',
  'Privacy & security': '隐私与安全',
  'Privacy Policy': '隐私政策',
  'Privacy policy': '隐私政策',
  'Terms of Service': '服务条款',
  'Terms of service': '服务条款',
  'Security': '安全',

  // ---- Live View & Remote Control ----
  'Watch live': '观看实时画面',
  'Watch Live': '观看实时画面',
  'Watching live': '正在观看实时画面',
  'Live view': '实时画面',
  'Live View': '实时画面',
  'Live preview': '实时预览',
  'Live Preview': '实时预览',
  'Live': '实时',
  'Take control': '接管控制',
  'Take Control': '接管控制',
  'Hand back': '交回控制',
  'Hand Back': '交回控制',
  'Hand back control': '交回控制权',
  'Hand Back Control': '交回控制权',
  'Return control': '交回控制',
  'Release control': '释放控制',
  'In control': '正在控制',
  'You are in control': '您正在控制',
  'Agent is in control': '智能体正在控制',
  'Request control': '请求控制权',
  'Stop watching': '停止观看',
  'Browser preview': '浏览器预览',
  'Screen preview': '屏幕预览',
  'Full screen': '全屏',
  'Fullscreen': '全屏',
  'Exit full screen': '退出全屏',

  // ---- Notifications ----
  'Turn on notifications': '开启通知',
  'Turn On Notifications': '开启通知',
  'Enable notifications': '开启通知',
  'Disable notifications': '关闭通知',
  'Notification settings': '通知设置',
  'Notification Settings': '通知设置',
  'Notifications': '通知',
  'Notification': '通知',
  'Push notifications': '推送通知',
  'Approval notifications': '审批通知',
  'Completion notifications': '完成通知',
  'Run notifications': '任务通知',
  'Error notifications': '错误通知',
  'Quiet hours': '免打扰时段',
  'Do not disturb': '勿扰模式',
  'Notification sound': '通知提示音',
  'Vibration': '振动',
  'Allow notifications': '允许通知',
  'Notifications are off': '通知已关闭',
  'Notifications are on': '通知已开启',
  'Stay updated on your runs': '及时掌握任务动态',
  'No notifications': '暂无通知',
  'Mark all as read': '全部标为已读',
  'Mark as read': '标为已读',
  'Mark as unread': '标为未读',

  // ---- Account & Sign-in ----
  'Continue with Google': '使用 Google 账号继续',
  'Sign in with Google': '使用 Google 账号登录',
  'Sign in': '登录',
  'Sign In': '登录',
  'Sign out': '退出登录',
  'Sign Out': '退出登录',
  'Switch account': '切换账号',
  'Switch Account': '切换账号',
  'Add account': '添加账号',
  'Manage your Google Account': '管理您的 Google 账号',
  'Account': '账号',
  'Account settings': '账号设置',
  'Account Settings': '账号设置',
  'Your account': '您的账号',
  'Profile': '个人资料',
  'Signed in as': '当前登录账号',
  'Not signed in': '未登录',

  // ---- Review, Diff, Code & Preview Tabs ----
  'Review Changes': '审查更改',
  'Review changes': '审查更改',
  'Review': '审核',
  'Review plan': '审查计划',
  'Review Plan': '审查计划',
  'Review diff': '审查差异',
  'Review Diff': '审查差异',
  'Review & approve': '审查并批准',
  'Review command': '审查命令',
  'Preview': '预览',
  'Code': '代码',
  'Diff': '差异',
  'Changes': '更改',
  'Changed files': '更改的文件',
  'Files changed': '个更改的文件',
  'Files': '文件',
  'File': '文件',
  'Terminal': '终端',
  'Console': '控制台',
  'Logs': '日志',
  'Output': '输出',
  'Artifacts': '产出物',
  'Plan': '计划',
  'Summary': '摘要',
  'Timeline': '时间线',
  'Activity': '活动',
  'Details': '详情',
  'Overview': '概览',
  'Chat': '对话',
  'Tasks': '任务',
  'Agents': '智能体',
  'Subagents': '子智能体',
  'Memory': '记忆',
  'History': '历史记录',
  'Inbox': '收件箱',
  'Home': '首页',
  'Explore': '探索',
  'Library': '资料库',
  'Search': '搜索',
  'Settings': '设置',

  // ---- Effort Levels, Models & Domains ----
  'Low': '低',
  'Medium': '中',
  'High': '高',
  'Extra': '超高',
  'Extra High': '超高',
  'Extra high': '超高',
  'Max': '极限',
  'Minimal': '极简',
  'Default': '默认',
  'Standard': '标准',
  'Fast': '快速',
  'Balanced': '均衡',
  'Deep': '深度',
  'Effort': '思考强度',
  'Thinking': '思考中',
  'Thinking…': '思考中…',
  'Thinking...': '思考中…',
  'Thinking level': '思考强度',
  'Reasoning effort': '推理强度',
  'Model': '模型',
  'Models': '模型',
  'Select model': '选择模型',
  'Switch model': '切换模型',
  'Default model': '默认模型',
  'Model tier': '模型档位',
  'Auto-select model': '自动选择模型',
  'Knowledge Work': '知识工作',
  'Knowledge work': '知识工作',
  'Software Engineering': '软件工程',
  'Software engineering': '软件工程',
  'General': '通用',
  'Coding': '编程',
  'Research': '研究',
  'Writing': '写作',
  'Design': '设计',
  'Data Analysis': '数据分析',
  'Planning': '规划',
  'Execution': '执行',
  'Review Mode': '审查模式',
  'Agent Mode': '智能体模式',
  'Chat Mode': '对话模式',
  'Safe Mode': '安全模式',
  'Sandbox': '沙盒',
  'Cloud': '云端',
  'Cloud Sandbox': '云端沙盒',
  'Local': '本地',
  'Local Machine': '本机',

  // ---- Approvals, Permissions & Actions (Zero Polarity Inversion) ----
  'Approve': '批准',
  'Approve once': '批准一次',
  'Approve Once': '批准一次',
  'Approve always': '始终批准',
  'Approve Always': '始终批准',
  'Approve all': '全部批准',
  'Approve All': '全部批准',
  'Approved': '已批准',
  'Allow': '允许',
  'Allow once': '允许一次',
  'Allow Once': '允许一次',
  'Allow always': '始终允许',
  'Allow Always': '始终允许',
  'Always allow': '始终允许',
  'Always Allow': '始终允许',
  'Allow all': '全部允许',
  'Allow All': '全部允许',
  'Allow for this session': '本次会话允许',
  'Allow in this workspace': '在此工作区允许',
  'Allow while using the app': '仅在使用应用时允许',
  'Only this time': '仅这一次',
  'Allowed': '已允许',
  'Deny': '拒绝',
  'Deny once': '拒绝一次',
  'Deny Once': '拒绝一次',
  'Deny always': '始终拒绝',
  'Always deny': '始终拒绝',
  'Denied': '已拒绝',
  'Reject': '拒绝',
  'Reject all': '全部拒绝',
  'Reject All': '全部拒绝',
  'Rejected': '已拒绝',
  'Decline': '拒绝',
  'Block': '阻止',
  'Don\'t allow': '不允许',
  'Do not allow': '不允许',
  'Accept': '接受',
  'Accept all': '全部接受',
  'Accept changes': '接受更改',
  'Reject changes': '拒绝更改',
  'Keep': '保留',
  'Discard': '丢弃',
  'Discard changes': '丢弃更改',
  'Revert': '还原',
  'Revert changes': '还原更改',
  'Apply': '应用',
  'Apply changes': '应用更改',
  'Approval required': '需要批准',
  'Action required': '需要操作',
  'Confirmation required': '需要确认',
  'Permission required': '需要权限',
  'Permission denied': '权限被拒绝',
  'Grant permission': '授予权限',
  'Permissions': '权限',
  'Open settings': '打开设置',
  'Open app settings': '打开应用设置',
  'Run command': '运行命令',
  'Command approval': '命令审批',
  'File access': '文件访问',
  'Network access': '网络访问',
  'Terminal access': '终端访问',
  'Browser access': '浏览器访问',
  'Camera permission': '相机权限',
  'Microphone permission': '麦克风权限',
  'Notification permission': '通知权限',
  'Storage permission': '存储权限',

  // ---- Voice, Attachments & Sharing ----
  'Voice': '语音',
  'Voice input': '语音输入',
  'Voice Input': '语音输入',
  'Voice mode': '语音模式',
  'Voice Mode': '语音模式',
  'Dictation': '语音听写',
  'Dictate': '语音听写',
  'Tap to speak': '点击说话',
  'Hold to speak': '按住说话',
  'Listening…': '正在聆听…',
  'Listening...': '正在聆听…',
  'Transcribing…': '正在转写…',
  'Transcribing...': '正在转写…',
  'Stop recording': '停止录音',
  'Start recording': '开始录音',
  'Speak now': '请开始说话',
  'Voice settings': '语音设置',
  'Attach': '添加附件',
  'Attach file': '添加文件',
  'Attach image': '添加图片',
  'Upload file': '上传文件',
  'Upload image': '上传图片',
  'Take photo': '拍照',
  'Choose from gallery': '从相册选择',
  'Choose file': '选择文件',
  'Browse files': '浏览文件',
  'Camera': '相机',
  'Gallery': '相册',
  'Photos': '照片',
  'Files & media': '文件与媒体',
  'Add context': '添加上下文',
  'Mention': '提及',
  'Send': '发送',
  'Send message': '发送消息',
  'Queue message': '加入消息队列',
  'Stop generating': '停止生成',
  'Regenerate': '重新生成',
  'Edit message': '编辑消息',
  'Copy message': '复制消息',
  'Copy code': '复制代码',
  'Copy link': '复制链接',
  'Copy path': '复制路径',
  'Copy': '复制',
  'Copied': '已复制',
  'Copied to clipboard': '已复制到剪贴板',
  'Paste': '粘贴',
  'Share': '分享',
  'Share link': '分享链接',
  'Export': '导出',
  'Download': '下载',
  'Save to device': '保存到设备',
  'Open in browser': '在浏览器中打开',
  'Open externally': '在外部应用中打开',

  // ---- Android Material Controls, Navigation & Dialogs ----
  'Back': '返回',
  'Navigate up': '返回上一级',
  'Close': '关闭',
  'Done': '完成',
  'Finish': '完成',
  'Next': '下一步',
  'Previous': '上一步',
  'Continue': '继续',
  'Skip': '跳过',
  'Cancel': '取消',
  'Confirm': '确认',
  'OK': '确定',
  'Yes': '是',
  'No': '否',
  'Save': '保存',
  'Save changes': '保存更改',
  'Reset': '重置',
  'Reset to defaults': '恢复默认设置',
  'Clear': '清除',
  'Clear all': '全部清除',
  'Clear history': '清除历史记录',
  'Clear cache': '清除缓存',
  'Delete': '删除',
  'Delete all': '全部删除',
  'Delete forever': '永久删除',
  'Remove': '移除',
  'Archive': '归档',
  'Unarchive': '取消归档',
  'Archived': '已归档',
  'Pin': '置顶',
  'Pinned': '已置顶',
  'Unpin': '取消置顶',
  'Rename': '重命名',
  'Edit': '编辑',
  'Duplicate': '创建副本',
  'Refresh': '刷新',
  'Reload': '重新加载',
  'Retry': '重试',
  'Try again': '重试',
  'Undo': '撤销',
  'Redo': '重做',
  'Select': '选择',
  'Select all': '全选',
  'Deselect all': '取消全选',
  'More': '更多',
  'More options': '更多选项',
  'Show more': '显示更多',
  'Show less': '收起',
  'See all': '查看全部',
  'View all': '查看全部',
  'View details': '查看详情',
  'Expand': '展开',
  'Expand all': '全部展开',
  'Collapse': '折叠',
  'Collapse all': '全部折叠',
  'Hide': '隐藏',
  'Show': '显示',
  'Filter': '筛选',
  'Filter by': '筛选条件',
  'Sort': '排序',
  'Sort by': '排序方式',
  'Newest first': '最新优先',
  'Oldest first': '最早优先',
  'Recently updated': '最近更新',
  'Alphabetical': '按字母排序',
  'Search…': '搜索…',
  'Search...': '搜索…',
  'Search runs': '搜索任务',
  'Search projects': '搜索项目',
  'Search files': '搜索文件',
  'Search settings': '搜索设置',
  'No results': '无结果',
  'No results found': '未找到结果',
  'Nothing here yet': '这里还没有内容',
  'No items': '暂无内容',
  'Empty': '空',

  // ---- Appearance, System, Bubbles, Billing & About ----
  'Appearance': '外观',
  'Theme': '主题',
  'Dark': '深色',
  'Light': '浅色',
  'System': '跟随系统',
  'System default': '跟随系统',
  'Follow system': '跟随系统',
  'Dark mode': '深色模式',
  'Light mode': '浅色模式',
  'Dynamic color': '动态取色',
  'Font size': '字体大小',
  'Language': '语言',
  'App language': '应用语言',
  'Bubbles': '气泡通知',
  'Chat bubbles': '对话气泡',
  'Floating bubbles': '悬浮气泡',
  'Enable bubbles': '开启气泡',
  'Haptic feedback': '触感反馈',
  'Sounds': '声音',
  'Sound effects': '音效',
  'Keep screen on': '保持屏幕常亮',
  'Background sync': '后台同步',
  'Battery optimization': '电池优化',
  'Data usage': '数据用量',
  'Storage': '存储空间',
  'Cache': '缓存',
  'Open source licenses': '开源许可',
  'Open-source licenses': '开源许可',
  'About': '关于',
  'Version': '版本',
  'Check for updates': '检查更新',
  'Update available': '有可用更新',
  'Up to date': '已是最新版本',
  'What\'s new': '更新日志',
  'Help': '帮助',
  'Help & feedback': '帮助与反馈',
  'Send feedback': '发送反馈',
  'Report a bug': '报告问题',
  'Report an issue': '报告问题',
  'Documentation': '文档',
  'Shortcuts': '快捷方式',
  'Quick settings': '快捷设置',
  'Developer options': '开发者选项',
  'Diagnostics': '诊断信息',
  'Export logs': '导出日志',
  'Billing': '账单',
  'Plan & billing': '方案与账单',
  'Subscription': '订阅',
  'Upgrade': '升级',
  'Upgrade plan': '升级方案',
  'Usage': '用量',
  'Quota': '配额',
  'AI Credits': 'AI 点数',
  'AI credits': 'AI 点数',

  // ---- Git, Diff & Code Review ----
  'Repository': '代码仓库',
  'Repositories': '代码仓库',
  'Branch': '分支',
  'Branches': '分支',
  'Current branch': '当前分支',
  'Switch branch': '切换分支',
  'Create branch': '新建分支',
  'Worktree': '工作树',
  'Worktrees': '工作树',
  'Commit': '提交',
  'Commits': '提交记录',
  'Commit changes': '提交更改',
  'Commit message': '提交说明',
  'Push': '推送',
  'Pull': '拉取',
  'Fetch': '拉取更新',
  'Merge': '合并',
  'Rebase': '变基',
  'Pull Request': '拉取请求',
  'Pull request': '拉取请求',
  'Create pull request': '创建拉取请求',
  'Open pull request': '打开拉取请求',
  'Additions': '新增',
  'Deletions': '删除',
  'Staged': '已暂存',
  'Unstaged': '未暂存',
  'Untracked': '未跟踪',
  'Modified': '已修改',
  'Added': '已新增',
  'Deleted': '已删除',
  'Renamed': '已重命名',
  'Unified diff': '统一差异视图',
  'Split diff': '并排差异视图',
  'Inline diff': '行内差异视图',
  'Show diff': '显示差异',
  'Hide diff': '隐藏差异',
  'View file': '查看文件',
  'Open file': '打开文件',
  'Line numbers': '行号',
  'Word wrap': '自动换行',
  'Syntax highlighting': '语法高亮',
  'No changes': '无更改',
  'No changes to review': '没有待审查的更改',
  'All changes reviewed': '已审查全部更改',

  // ---- Status, Loading, Errors & Relative Time ----
  'Loading…': '正在加载…',
  'Loading...': '正在加载…',
  'Loading': '加载中',
  'Initializing…': '正在初始化…',
  'Starting…': '正在启动…',
  'Starting...': '正在启动…',
  'Stopping…': '正在停止…',
  'Saving…': '正在保存…',
  'Syncing…': '正在同步…',
  'Preparing…': '正在准备…',
  'Working…': '处理中…',
  'Generating…': '正在生成…',
  'Analyzing…': '正在分析…',
  'Searching…': '正在搜索…',
  'Downloading…': '正在下载…',
  'Uploading…': '正在上传…',
  'Installing…': '正在安装…',
  'Updating…': '正在更新…',
  'Running': '运行中',
  'Completed': '已完成',
  'Finished': '已完成',
  'Succeeded': '已成功',
  'Success': '成功',
  'Failed': '失败',
  'Error': '错误',
  'Warning': '警告',
  'Info': '信息',
  'Paused': '已暂停',
  'Stopped': '已停止',
  'Canceled': '已取消',
  'Cancelled': '已取消',
  'Pending': '等待中',
  'Queued': '排队中',
  'Waiting': '等待中',
  'Waiting for you': '等待您的操作',
  'Waiting for approval': '等待您的批准',
  'Waiting for input': '等待您的输入',
  'In progress': '进行中',
  'In Progress': '进行中',
  'Scheduled': '已排程',
  'Ready': '就绪',
  'Active': '活跃',
  'Inactive': '未启用',
  'Enabled': '已启用',
  'Disabled': '已停用',
  'On': '开启',
  'Off': '关闭',
  'All': '全部',
  'None': '无',
  'No internet connection': '无网络连接',
  'You\'re offline': '您当前处于离线状态',
  'You are offline': '您当前处于离线状态',
  'Connection lost': '连接已断开',
  'Connection failed': '连接失败',
  'Connection timed out': '连接超时',
  'Unable to connect': '无法连接',
  'Something went wrong': '出了点问题',
  'Something went wrong.': '出了点问题。',
  'Unexpected error': '发生意外错误',
  'Network error': '网络错误',
  'Server error': '服务器错误',
  'Rate limit reached': '已达到速率限制',
  'Quota exceeded': '已超出配额',
  'Session expired': '会话已过期',
  'Please try again': '请重试',
  'Please try again later': '请稍后重试',
  'Check your connection': '请检查您的网络连接',
  'Just now': '刚刚',
  'Now': '现在',
  'Today': '今天',
  'Yesterday': '昨天',
  'Tomorrow': '明天',
  'This week': '本周',
  'Last week': '上周',
  'This month': '本月',
  'Earlier': '更早',
  'Older': '更早',
  'Recent': '最近',
  'Recently': '最近',
  'Never': '从未',
  'Always': '始终',
  'Once': '一次',
  'Get started': '开始使用',
  'Get Started': '开始使用',
  'Welcome to Antigravity': '欢迎使用 Antigravity',
  'Welcome back': '欢迎回来',
  'Set up': '设置',
  'Set up now': '立即设置',
  'Not now': '暂不',
  'Maybe later': '稍后再说',
  'Got it': '知道了',
  'Learn more': '了解更多',
  'Dismiss': '关闭',
  'Dismiss all': '全部忽略',
  'You\'re all caught up': '已全部处理完毕',
  'All caught up': '已全部处理完毕',
};

// ============================================================================
// 4. Curated Mobile + Desktop Parameterized Dynamic Rules (125+ rules)
//    Placed FIRST in dynamic-rules.json so Android-tailored patterns win
//    before upstream extracted rules. Every regex is Java Pattern-compatible.
// ============================================================================
const CURATED_DYNAMIC_RULES = [
  // ---- Connection & Device Statuses ----
  {
    keys: ['connected'],
    pattern: '^Connected\\s*·\\s*Direct(?:\\s+on\\s+your\\s+local\\s+network)?$',
    flags: 'i',
    replacement: '已连接 · 局域网直连',
    translateGroups: [],
  },
  {
    keys: ['connected'],
    pattern: '^Connected\\s*·\\s*Relayed(?:\\s+remotely)?$',
    flags: 'i',
    replacement: '已连接 · 远程中继',
    translateGroups: [],
  },
  {
    keys: ['connected'],
    pattern: '^Connected\\s+to\\s+WSL:\\s*(.+)$',
    flags: 'i',
    replacement: '已连接到 WSL：$1',
    translateGroups: [],
  },
  {
    keys: ['connected'],
    pattern: '^Connected\\s+to\\s+(.+)$',
    flags: 'i',
    replacement: '已连接到 $1',
    translateGroups: [],
  },
  {
    keys: ['connecting'],
    pattern: '^Connecting\\s+to\\s+(.+?)(?:\\.{3}|…)?$',
    flags: 'i',
    replacement: '正在连接到 $1…',
    translateGroups: [],
  },
  {
    keys: ['reconnecting'],
    pattern: '^Reconnecting\\s+to\\s+(.+?)(?:\\.{3}|…)?$',
    flags: 'i',
    replacement: '正在重新连接到 $1…',
    translateGroups: [],
  },
  {
    keys: ['disconnected'],
    pattern: '^Disconnected\\s+from\\s+(.+)$',
    flags: 'i',
    replacement: '已断开与 $1 的连接',
    translateGroups: [],
  },
  {
    keys: ['offline'],
    pattern: '^Offline\\s*·\\s*Last\\s+seen\\s+(.+)$',
    flags: 'i',
    replacement: '离线 · 上次在线 $1',
    translateGroups: [1],
  },
  {
    keys: ['available'],
    pattern: '^Available\\s+on\\s+(.+)$',
    flags: 'i',
    replacement: '在 $1 上可用',
    translateGroups: [1],
  },
  {
    keys: ['paired'],
    pattern: '^Paired\\s+with\\s+(.+)$',
    flags: 'i',
    replacement: '已与 $1 配对',
    translateGroups: [],
  },
  {
    keys: ['unpair'],
    pattern: '^Unpair\\s+([^?\\r\\n]{1,80})\\??$',
    flags: 'i',
    replacement: '取消配对 $1？',
    translateGroups: [],
  },
  {
    keys: ['remove'],
    pattern: '^Remove\\s+([^?\\r\\n]{1,80})\\s+from\\s+connected\\s+(?:machines|devices|computers)\\??$',
    flags: 'i',
    replacement: '从已连接设备中移除 $1？',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+(?:connected\\s+)?devices?\\s+connected$',
    flags: 'i',
    replacement: '已连接 $1 台设备',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+(?:connected\\s+)?(?:machines?|computers?)\\s+(?:connected|online)$',
    flags: 'i',
    replacement: '$1 台电脑在线',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+(?:machines?|computers?)\\s+available$',
    flags: 'i',
    replacement: '$1 台电脑可用',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+devices?$',
    flags: 'i',
    replacement: '$1 台设备',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+(?:machines?|computers?)$',
    flags: 'i',
    replacement: '$1 台电脑',
    translateGroups: [],
  },

  // ---- Runs, Tasks, Agents & Progress Counters ----
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+runs?\\s+needs?\\s+you$',
    flags: 'i',
    replacement: '$1 个任务需要处理',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+needs?\\s+you$',
    flags: 'i',
    replacement: '$1 项需要处理',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+active\\s+runs?$',
    flags: 'i',
    replacement: '$1 个运行中任务',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+finished\\s+runs?$',
    flags: 'i',
    replacement: '$1 个已完成任务',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+failed\\s+runs?$',
    flags: 'i',
    replacement: '$1 个失败任务',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+paused\\s+runs?$',
    flags: 'i',
    replacement: '$1 个已暂停任务',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+pending\\s+approvals?$',
    flags: 'i',
    replacement: '$1 项待批准',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+runs?$',
    flags: 'i',
    replacement: '$1 个任务',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+tasks?$',
    flags: 'i',
    replacement: '$1 个任务',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+background\\s+tasks?$',
    flags: 'i',
    replacement: '$1 个后台任务',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+agents?$',
    flags: 'i',
    replacement: '$1 个智能体',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+subagents?$',
    flags: 'i',
    replacement: '$1 个子智能体',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+steps?$',
    flags: 'i',
    replacement: '$1 个步骤',
    translateGroups: [],
  },
  {
    keys: ['step'],
    pattern: '^Step\\s+(\\d+)\\s+of\\s+(\\d+)$',
    flags: 'i',
    replacement: '第 $1 / $2 步',
    translateGroups: [],
  },
  {
    keys: ['step'],
    pattern: '^Step\\s+(\\d+)\\s*:\\s*(.+)$',
    flags: 'i',
    replacement: '步骤 $1：$2',
    translateGroups: [2],
  },
  {
    keys: ['turn'],
    pattern: '^Turn\\s+(\\d+)$',
    flags: 'i',
    replacement: '第 $1 轮',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+turns?$',
    flags: 'i',
    replacement: '$1 轮对话',
    translateGroups: [],
  },
  {
    keys: ['running'],
    pattern: '^Running\\s+on\\s+([^\\r\\n]{1,80})$',
    flags: 'i',
    replacement: '正在 $1 上运行',
    translateGroups: [],
  },
  {
    keys: ['running'],
    pattern: '^Running\\s+for\\s+(\\d+)\\s*s(?:ec(?:ond)?s?)?$',
    flags: 'i',
    replacement: '已运行 $1 秒',
    translateGroups: [],
  },
  {
    keys: ['running'],
    pattern: '^Running\\s+for\\s+(\\d+)\\s*m(?:in(?:ute)?s?)?$',
    flags: 'i',
    replacement: '已运行 $1 分钟',
    translateGroups: [],
  },
  {
    keys: ['running'],
    pattern: '^Running\\s+for\\s+(\\d+)\\s*h(?:our)?s?$',
    flags: 'i',
    replacement: '已运行 $1 小时',
    translateGroups: [],
  },
  {
    keys: ['finished', 'completed'],
    pattern: '^(?:Finished|Completed)\\s+in\\s+(\\d+)\\s*s(?:ec(?:ond)?s?)?$',
    flags: 'i',
    replacement: '已完成（用时 $1 秒）',
    translateGroups: [],
  },
  {
    keys: ['finished', 'completed'],
    pattern: '^(?:Finished|Completed)\\s+in\\s+(\\d+)\\s*m(?:in(?:ute)?s?)?$',
    flags: 'i',
    replacement: '已完成（用时 $1 分钟）',
    translateGroups: [],
  },
  {
    keys: ['finished', 'completed'],
    pattern: '^(?:Finished|Completed)\\s+in\\s+(\\d+)\\s*h(?:our)?s?$',
    flags: 'i',
    replacement: '已完成（用时 $1 小时）',
    translateGroups: [],
  },
  {
    keys: ['queued'],
    pattern: '^Queued\\s+on\\s+([^\\r\\n]{1,80})$',
    flags: 'i',
    replacement: '正在 $1 上排队',
    translateGroups: [],
  },
  {
    keys: ['started'],
    pattern: '^Started\\s+by\\s+([^\\r\\n]{1,80})$',
    flags: 'i',
    replacement: '由 $1 启动',
    translateGroups: [],
  },

  // ---- Relative Timestamps & Schedules ----
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s*s(?:ec(?:ond)?s?)?\\s+ago$',
    flags: 'i',
    replacement: '$1 秒前',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s*m(?:in(?:ute)?s?)?\\s+ago$',
    flags: 'i',
    replacement: '$1 分钟前',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s*h(?:r|our)?s?\\s+ago$',
    flags: 'i',
    replacement: '$1 小时前',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s*d(?:ay)?s?\\s+ago$',
    flags: 'i',
    replacement: '$1 天前',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s*w(?:eek)?s?\\s+ago$',
    flags: 'i',
    replacement: '$1 周前',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s*mo(?:nth)?s?\\s+ago$',
    flags: 'i',
    replacement: '$1 个月前',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s*y(?:ear)?s?\\s+ago$',
    flags: 'i',
    replacement: '$1 年前',
    translateGroups: [],
  },
  {
    keys: ['in'],
    pattern: '^in\\s+(\\d+)\\s*s(?:ec(?:ond)?s?)?$',
    flags: 'i',
    replacement: '$1 秒后',
    translateGroups: [],
  },
  {
    keys: ['in'],
    pattern: '^in\\s+(\\d+)\\s*m(?:in(?:ute)?s?)?$',
    flags: 'i',
    replacement: '$1 分钟后',
    translateGroups: [],
  },
  {
    keys: ['in'],
    pattern: '^in\\s+(\\d+)\\s*h(?:r|our)?s?$',
    flags: 'i',
    replacement: '$1 小时后',
    translateGroups: [],
  },
  {
    keys: ['in'],
    pattern: '^in\\s+(\\d+)\\s*d(?:ay)?s?$',
    flags: 'i',
    replacement: '$1 天后',
    translateGroups: [],
  },
  {
    keys: ['last'],
    pattern: '^Last\\s+seen\\s+(.+)$',
    flags: 'i',
    replacement: '上次在线：$1',
    translateGroups: [1],
  },
  {
    keys: ['last'],
    pattern: '^Last\\s+active\\s+(.+)$',
    flags: 'i',
    replacement: '上次活跃：$1',
    translateGroups: [1],
  },
  {
    keys: ['last'],
    pattern: '^Last\\s+run\\s*:?\\s*(.+)$',
    flags: 'i',
    replacement: '上次运行：$1',
    translateGroups: [1],
  },
  {
    keys: ['next'],
    pattern: '^Next\\s+run\\s*:?\\s*(.+)$',
    flags: 'i',
    replacement: '下次运行：$1',
    translateGroups: [1],
  },
  {
    keys: ['updated'],
    pattern: '^Updated\\s+(.+)$',
    flags: 'i',
    replacement: '更新于 $1',
    translateGroups: [1],
  },
  {
    keys: ['created'],
    pattern: '^Created\\s+(.+)$',
    flags: 'i',
    replacement: '创建于 $1',
    translateGroups: [1],
  },
  {
    keys: ['expires'],
    pattern: '^Expires\\s+in\\s+(\\d+)\\s*m(?:in(?:ute)?s?)?$',
    flags: 'i',
    replacement: '$1 分钟后过期',
    translateGroups: [],
  },
  {
    keys: ['expires'],
    pattern: '^Expires\\s+in\\s+(\\d+)\\s*h(?:our)?s?$',
    flags: 'i',
    replacement: '$1 小时后过期',
    translateGroups: [],
  },
  {
    keys: ['expires'],
    pattern: '^Expires\\s+in\\s+(\\d+)\\s*d(?:ay)?s?$',
    flags: 'i',
    replacement: '$1 天后过期',
    translateGroups: [],
  },
  {
    keys: ['resets', 'reset'],
    pattern: '^Resets?\\s+in\\s+(\\d+)\\s*m(?:in(?:ute)?s?)?$',
    flags: 'i',
    replacement: '$1 分钟后重置',
    translateGroups: [],
  },
  {
    keys: ['resets', 'reset'],
    pattern: '^Resets?\\s+in\\s+(\\d+)\\s*h(?:our)?s?$',
    flags: 'i',
    replacement: '$1 小时后重置',
    translateGroups: [],
  },
  {
    keys: ['resets', 'reset'],
    pattern: '^Resets?\\s+in\\s+(\\d+)\\s*d(?:ay)?s?$',
    flags: 'i',
    replacement: '$1 天后重置',
    translateGroups: [],
  },
  {
    keys: ['every'],
    pattern: '^Every\\s+(\\d+)\\s+minutes?$',
    flags: 'i',
    replacement: '每 $1 分钟',
    translateGroups: [],
  },
  {
    keys: ['every'],
    pattern: '^Every\\s+(\\d+)\\s+hours?$',
    flags: 'i',
    replacement: '每 $1 小时',
    translateGroups: [],
  },
  {
    keys: ['daily'],
    pattern: '^Daily\\s+at\\s+(.+)$',
    flags: 'i',
    replacement: '每天 $1',
    translateGroups: [],
  },

  // ---- Permissions & Approval Prompts (Strict Polarity) ----
  {
    keys: ['allow'],
    pattern: '^Allow\\s+this\\s+plugin\\s+to\\s+([^?\\r\\n]{1,160})\\?$',
    flags: 'i',
    replacement: '允许此插件执行“$1”吗？',
    translateGroups: [1],
  },
  {
    keys: ['allow'],
    pattern: '^Allow\\s+the\\s+([^?\\r\\n]{1,80}?)\\s+plugin\\s+to\\s+([^?\\r\\n]{1,160})\\?$',
    flags: 'i',
    replacement: '允许 $1 插件执行“$2”吗？',
    translateGroups: [2],
  },
  {
    keys: ['allow'],
    pattern: '^Allow\\s+access\\s+to\\s+([^?\\r\\n]{1,120})\\?$',
    flags: 'i',
    replacement: '允许访问 $1 吗？',
    translateGroups: [],
  },
  {
    keys: ['allow'],
    pattern: '^Allow\\s+([^?\\r\\n]{1,60}?)\\s+to\\s+([^?\\r\\n]{1,140})\\?$',
    flags: 'i',
    replacement: '允许 $1 $2 吗？',
    translateGroups: [2],
  },
  {
    keys: ['always'],
    pattern: '^Always\\s+allow\\s+([^?\\r\\n]{1,120})\\??$',
    flags: 'i',
    replacement: '始终允许 $1',
    translateGroups: [],
  },
  {
    keys: ['approve'],
    pattern: '^Approve\\s+([^?\\r\\n]{1,120})\\?$',
    flags: 'i',
    replacement: '批准 $1 吗？',
    translateGroups: [1],
  },
  {
    keys: ['deny'],
    pattern: '^Deny\\s+access\\s+to\\s+([^?\\r\\n]{1,120})\\?$',
    flags: 'i',
    replacement: '拒绝访问 $1 吗？',
    translateGroups: [],
  },
  {
    keys: ['deny'],
    pattern: '^Deny\\s+([^?\\r\\n]{1,120})\\?$',
    flags: 'i',
    replacement: '拒绝 $1 吗？',
    translateGroups: [1],
  },
  {
    keys: ['reject'],
    pattern: '^Reject\\s+([^?\\r\\n]{1,120})\\?$',
    flags: 'i',
    replacement: '拒绝 $1 吗？',
    translateGroups: [1],
  },
  {
    keys: ['needs'],
    pattern: '^Needs\\s+your\\s+approval\\s*:\\s*(.+)$',
    flags: 'i',
    replacement: '需要您的批准：$1',
    translateGroups: [1],
  },
  {
    keys: ['waiting'],
    pattern: '^Waiting\\s+for\\s+your\\s+approval\\s+to\\s+(.+)$',
    flags: 'i',
    replacement: '等待您批准：$1',
    translateGroups: [1],
  },
  {
    keys: ['waiting'],
    pattern: '^Waiting\\s+for\\s+approval\\s+on\\s+(.+)$',
    flags: 'i',
    replacement: '正在 $1 上等待批准',
    translateGroups: [],
  },
  {
    keys: ['command'],
    pattern: '^Command\\s+requires\\s+approval\\s*:\\s*(.+)$',
    flags: 'i',
    replacement: '命令需要批准：$1',
    translateGroups: [],
  },
  {
    keys: null,
    pattern: '^([^\\r\\n]{1,60})\\s+wants\\s+to\\s+run\\s+a\\s+command\\.?$',
    flags: 'i',
    replacement: '$1 请求运行命令',
    translateGroups: [],
  },
  {
    keys: null,
    pattern: '^([^\\r\\n]{1,60})\\s+wants\\s+to\\s+edit\\s+([^\\r\\n]{1,120})$',
    flags: 'i',
    replacement: '$1 请求编辑 $2',
    translateGroups: [],
  },
  {
    keys: null,
    pattern: '^([^\\r\\n]{1,60})\\s+wants\\s+to\\s+access\\s+([^\\r\\n]{1,120})$',
    flags: 'i',
    replacement: '$1 请求访问 $2',
    translateGroups: [],
  },
  {
    keys: null,
    pattern: '^([^\\r\\n]{1,60})\\s+needs\\s+your\\s+approval\\.?$',
    flags: 'i',
    replacement: '$1 需要您的批准',
    translateGroups: [],
  },
  {
    keys: null,
    pattern: '^([^\\r\\n]{1,60})\\s+needs\\s+your\\s+input\\.?$',
    flags: 'i',
    replacement: '$1 需要您的输入',
    translateGroups: [],
  },
  {
    keys: null,
    pattern: '^([^\\r\\n]{1,60})\\s+needs\\s+your\\s+attention\\.?$',
    flags: 'i',
    replacement: '$1 需要您的关注',
    translateGroups: [],
  },

  // ---- Code Review, Git & Diff Counters ----
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+files?\\s+changed$',
    flags: 'i',
    replacement: '已更改 $1 个文件',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+changed\\s+files?$',
    flags: 'i',
    replacement: '$1 个更改的文件',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+additions?,\\s*(\\d+)\\s+deletions?$',
    flags: 'i',
    replacement: '新增 $1 行，删除 $2 行',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+changes?\\s+to\\s+review$',
    flags: 'i',
    replacement: '$1 处更改待审查',
    translateGroups: [],
  },
  {
    keys: ['review'],
    pattern: '^Review\\s+(\\d+)\\s+changes?$',
    flags: 'i',
    replacement: '审查 $1 处更改',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+unresolved\\s+comments?$',
    flags: 'i',
    replacement: '$1 条未解决评论',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+comments?$',
    flags: 'i',
    replacement: '$1 条评论',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+commits?\\s+ahead$',
    flags: 'i',
    replacement: '领先 $1 个提交',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+commits?\\s+behind$',
    flags: 'i',
    replacement: '落后 $1 个提交',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+commits?$',
    flags: 'i',
    replacement: '$1 个提交',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+conflicts?$',
    flags: 'i',
    replacement: '$1 处冲突',
    translateGroups: [],
  },
  {
    keys: ['branch'],
    pattern: '^Branch\\s*:\\s*(.+)$',
    flags: 'i',
    replacement: '分支：$1',
    translateGroups: [],
  },
  {
    keys: ['repository', 'repo'],
    pattern: '^Repo(?:sitory)?\\s*:\\s*(.+)$',
    flags: 'i',
    replacement: '仓库：$1',
    translateGroups: [],
  },
  {
    keys: ['modified'],
    pattern: '^Modified\\s+in\\s+([^\\r\\n]{1,120})$',
    flags: 'i',
    replacement: '已在 $1 中修改',
    translateGroups: [],
  },
  {
    keys: ['viewing'],
    pattern: '^Viewing\\s+([^\\r\\n]{1,120})$',
    flags: 'i',
    replacement: '正在查看 $1',
    translateGroups: [],
  },

  // ---- Models, Effort Tiers, Quota & Account ----
  {
    keys: null,
    pattern: '^([^\\r\\n·]{2,80}?)\\s*·\\s*Low$',
    flags: '',
    replacement: '$1 · 低',
    translateGroups: [],
  },
  {
    keys: null,
    pattern: '^([^\\r\\n·]{2,80}?)\\s*·\\s*Medium$',
    flags: '',
    replacement: '$1 · 中',
    translateGroups: [],
  },
  {
    keys: null,
    pattern: '^([^\\r\\n·]{2,80}?)\\s*·\\s*High$',
    flags: '',
    replacement: '$1 · 高',
    translateGroups: [],
  },
  {
    keys: null,
    pattern: '^([^\\r\\n·]{2,80}?)\\s*·\\s*Extra(?:\\s+High)?$',
    flags: 'i',
    replacement: '$1 · 超高',
    translateGroups: [],
  },
  {
    keys: null,
    pattern: '^([^\\r\\n·]{2,80}?)\\s*·\\s*Max$',
    flags: '',
    replacement: '$1 · 极限',
    translateGroups: [],
  },
  {
    keys: ['model'],
    pattern: '^Model\\s*:\\s*(.+)$',
    flags: 'i',
    replacement: '模型：$1',
    translateGroups: [],
  },
  {
    keys: ['effort'],
    pattern: '^Effort\\s*:\\s*(.+)$',
    flags: 'i',
    replacement: '思考强度：$1',
    translateGroups: [1],
  },
  {
    keys: ['using'],
    pattern: '^Using\\s+([A-Za-z0-9._ -]{2,60})$',
    flags: 'i',
    replacement: '正在使用 $1',
    translateGroups: [],
  },
  {
    keys: ['switched'],
    pattern: '^Switched\\s+to\\s+(.+)$',
    flags: 'i',
    replacement: '已切换到 $1',
    translateGroups: [1],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+(?:\\.\\d+)?)%\\s+remaining$',
    flags: 'i',
    replacement: '剩余 $1%',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+(?:\\.\\d+)?)%\\s*left$',
    flags: 'i',
    replacement: '可用 $1%',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+(?:\\.\\d+)?)%\\s+used$',
    flags: 'i',
    replacement: '已使用 $1%',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^([\\d,]+)\\s+AI\\s+credits?(?:\\s+remaining)?$',
    flags: 'i',
    replacement: '剩余 $1 个 AI 点数',
    translateGroups: [],
  },
  {
    keys: ['signed'],
    pattern: '^Signed\\s+in\\s+as\\s+(.+)$',
    flags: 'i',
    replacement: '当前登录：$1',
    translateGroups: [],
  },
  {
    keys: ['your'],
    pattern: '^Your\\s+Plan\\s*:\\s*(.+)$',
    flags: 'i',
    replacement: '当前方案：$1',
    translateGroups: [1],
  },

  // ---- Plugins, Projects, Search, Lists & Counters ----
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+plugins?\\s+connected$',
    flags: 'i',
    replacement: '已连接 $1 个插件',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+plugins?$',
    flags: 'i',
    replacement: '$1 个插件',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+skills?\\s+enabled$',
    flags: 'i',
    replacement: '已启用 $1 个技能',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+projects?$',
    flags: 'i',
    replacement: '$1 个项目',
    translateGroups: [],
  },
  {
    keys: ['project'],
    pattern: '^Project\\s*:\\s*(.+)$',
    flags: 'i',
    replacement: '项目：$1',
    translateGroups: [],
  },
  {
    keys: ['workspace'],
    pattern: '^Workspace\\s*:\\s*(.+)$',
    flags: 'i',
    replacement: '工作区：$1',
    translateGroups: [],
  },
  {
    keys: ['reconnect'],
    pattern: '^Reconnect\\s+([^\\r\\n]{1,80})$',
    flags: 'i',
    replacement: '重新连接 $1',
    translateGroups: [],
  },
  {
    keys: null,
    pattern: '^([^\\r\\n]{1,60})\\s+needs\\s+reconnect$',
    flags: 'i',
    replacement: '$1 需要重新连接',
    translateGroups: [],
  },
  {
    keys: ['delete'],
    pattern: '^Delete\\s+(?:run|task|project|conversation)\\s+[“"]([^”"\\r\\n]{1,100})[”"]\\??$',
    flags: 'i',
    replacement: '删除“$1”？',
    translateGroups: [],
  },
  {
    keys: ['archive'],
    pattern: '^Archive\\s+[“"]([^”"\\r\\n]{1,100})[”"]\\??$',
    flags: 'i',
    replacement: '归档“$1”？',
    translateGroups: [],
  },
  {
    keys: ['search'],
    pattern: '^Search\\s+in\\s+([^\\r\\n]{1,80})(?:\\.{3}|…)?$',
    flags: 'i',
    replacement: '在 $1 中搜索…',
    translateGroups: [],
  },
  {
    keys: ['filter'],
    pattern: '^Filter\\s+by\\s+([^\\r\\n]{1,80})$',
    flags: 'i',
    replacement: '按 $1 筛选',
    translateGroups: [1],
  },
  {
    keys: ['no'],
    pattern: '^No\\s+results\\s+for\\s+[“"]?([^”"\\r\\n]{1,100})[”"]?\\.?$',
    flags: 'i',
    replacement: '未找到与“$1”相关的结果',
    translateGroups: [],
  },
  {
    keys: ['no'],
    pattern: '^No\\s+settings\\s+match\\s+[“"]?([^”"\\r\\n]{1,100})[”"]?\\.?$',
    flags: 'i',
    replacement: '未找到与“$1”匹配的设置',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+results?$',
    flags: 'i',
    replacement: '$1 条结果',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+items?$',
    flags: 'i',
    replacement: '$1 项',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+selected$',
    flags: 'i',
    replacement: '已选择 $1 项',
    translateGroups: [],
  },
  {
    keys: ['__other__'],
    pattern: '^\\+(\\d+)\\s+more$',
    flags: 'i',
    replacement: '还有 $1 项',
    translateGroups: [],
  },
  {
    keys: ['show'],
    pattern: '^Show\\s+(\\d+)\\s+more$',
    flags: 'i',
    replacement: '再显示 $1 项',
    translateGroups: [],
  },
  {
    keys: ['view', 'see'],
    pattern: '^(?:View|See)\\s+all\\s+(\\d+)\\s+(.+)$',
    flags: 'i',
    replacement: '查看全部 $1 个$2',
    translateGroups: [2],
  },

  // ---- Live View, Remote Control, Greetings & Notifications ----
  {
    keys: ['watching'],
    pattern: '^Watching\\s+([^\\r\\n]{1,80})\\s+live$',
    flags: 'i',
    replacement: '正在观看 $1 的实时画面',
    translateGroups: [],
  },
  {
    keys: ['controlling'],
    pattern: '^Controlling\\s+([^\\r\\n]{1,80})$',
    flags: 'i',
    replacement: '正在控制 $1',
    translateGroups: [],
  },
  {
    keys: ['live'],
    pattern: '^Live\\s+on\\s+([^\\r\\n]{1,80})$',
    flags: 'i',
    replacement: '在 $1 上实时运行',
    translateGroups: [],
  },
  {
    keys: ['hey'],
    pattern: '^Hey,\\s+([^!\\r\\n]{1,40})!?$',
    flags: 'i',
    replacement: '嗨，$1！',
    translateGroups: [],
  },
  {
    keys: ['welcome'],
    pattern: '^Welcome\\s+back,\\s+([^!\\r\\n]{1,40})!?$',
    flags: 'i',
    replacement: '欢迎回来，$1！',
    translateGroups: [],
  },
  {
    keys: ['good'],
    pattern: '^Good\\s+to\\s+see\\s+you,\\s+([^!\\r\\n]{1,40})!?$',
    flags: 'i',
    replacement: '很高兴再次见到你，$1！',
    translateGroups: [],
  },
  {
    keys: ['__digit__'],
    pattern: '^(\\d+)\\s+unread\\s+notifications?$',
    flags: 'i',
    replacement: '$1 条未读通知',
    translateGroups: [],
  },
  {
    keys: ['downloading'],
    pattern: '^Downloading\\s+([^\\r\\n]{1,120}?)(?:\\.{3}|…)?$',
    flags: 'i',
    replacement: '正在下载 $1…',
    translateGroups: [],
  },
  {
    keys: ['uploading'],
    pattern: '^Uploading\\s+([^\\r\\n]{1,120}?)(?:\\.{3}|…)?$',
    flags: 'i',
    replacement: '正在上传 $1…',
    translateGroups: [],
  },
  {
    keys: ['installing'],
    pattern: '^Installing\\s+([^\\r\\n]{1,120}?)(?:\\.{3}|…)?$',
    flags: 'i',
    replacement: '正在安装 $1…',
    translateGroups: [],
  },
  {
    keys: ['updating'],
    pattern: '^Updating\\s+([^\\r\\n]{1,120}?)(?:\\.{3}|…)?$',
    flags: 'i',
    replacement: '正在更新 $1…',
    translateGroups: [],
  },
  {
    keys: ['loading'],
    pattern: '^Loading\\s+([^\\r\\n]{1,120}?)(?:\\.{3}|…)?$',
    flags: 'i',
    replacement: '正在加载 $1…',
    translateGroups: [1],
  },
  {
    keys: ['failed'],
    pattern: '^Failed\\s+to\\s+connect\\s+to\\s+([^\\r\\n]{1,120})$',
    flags: 'i',
    replacement: '无法连接到 $1',
    translateGroups: [],
  },
  {
    keys: ['failed'],
    pattern: '^Failed\\s+to\\s+load\\s+([^\\r\\n]{1,120})$',
    flags: 'i',
    replacement: '加载 $1 失败',
    translateGroups: [1],
  },
  {
    keys: ['failed'],
    pattern: '^Failed\\s*:\\s*([^\\r\\n]{1,200})$',
    flags: 'i',
    replacement: '失败：$1',
    translateGroups: [1],
  },
  {
    keys: ['error'],
    pattern: '^Error\\s*:\\s*([^\\r\\n]{1,200})$',
    flags: 'i',
    replacement: '错误：$1',
    translateGroups: [1],
  },
  {
    keys: ['warning'],
    pattern: '^Warning\\s*:\\s*([^\\r\\n]{1,200})$',
    flags: 'i',
    replacement: '警告：$1',
    translateGroups: [1],
  },
  {
    keys: ['version'],
    pattern: '^Version\\s+([0-9][A-Za-z0-9._+-]{0,40})$',
    flags: 'i',
    replacement: '版本 $1',
    translateGroups: [],
  },
];

// ============================================================================
// 5. Network Download Helpers (STRICTLY allowlisted MIT files only)
// ============================================================================
async function fetchUpstreamFile(relPath) {
  if (!ALLOWED_UPSTREAM_FILES.includes(relPath)) {
    throw new Error(`Refused to download non-allowlisted upstream path: ${relPath}`);
  }
  const url = `${RAW_BASE}/${relPath}`;
  const res = await fetch(url, {
    headers: { 'User-Agent': 'antigravity-android-zh-corpus-sync/1.0' },
  });
  if (!res.ok) {
    throw new Error(`HTTP ${res.status} downloading ${url}`);
  }
  return await res.text();
}

function resolveUpstreamCommit() {
  try {
    const out = execFileSync(
      'git',
      ['ls-remote', `https://github.com/${UPSTREAM_REPO}.git`, `refs/heads/${UPSTREAM_BRANCH}`],
      { encoding: 'utf8', timeout: 8000, stdio: ['ignore', 'pipe', 'ignore'] },
    ).trim();
    const sha = out.split(/\s+/)[0];
    if (sha && /^[0-9a-f]{40}$/i.test(sha)) {
      return sha;
    }
  } catch {
    // Fallback gracefully if git or network ls-remote is unavailable
  }
  return UPSTREAM_BRANCH;
}

// ============================================================================
// 6. Safe VM Sandbox Extraction of src/dictionary.js
// ============================================================================
function extractDictionaryModule(dictionaryJsSource) {
  const sandbox = Object.create(null);
  sandbox.module = { exports: {} };
  sandbox.exports = sandbox.module.exports;
  const ctx = vm.createContext(sandbox);
  vm.runInContext(dictionaryJsSource, ctx, {
    filename: 'src/dictionary.js',
    timeout: 5000,
  });
  const exported = sandbox.module.exports;
  if (!exported || typeof exported.dictionary !== 'object' || typeof exported.coreWords !== 'object') {
    throw new Error('Failed to extract { dictionary, coreWords } from src/dictionary.js');
  }
  const cleanDict = {};
  for (const [k, v] of Object.entries(exported.dictionary)) {
    if (typeof k === 'string' && typeof v === 'string' && k.length > 0 && v.length > 0) {
      cleanDict[k] = v;
    }
  }
  const cleanCore = {};
  for (const [k, v] of Object.entries(exported.coreWords)) {
    if (typeof k === 'string' && typeof v === 'string' && k.length > 0 && v.length > 0) {
      cleanCore[k.toLowerCase()] = v;
    }
  }
  return { dictionary: cleanDict, coreWords: cleanCore };
}

// ============================================================================
// 7. Portable Dynamic Rule Extractor from src/dom-translator.js
// ============================================================================
function readRegexLiteral(str, slashIdx) {
  if (str[slashIdx] !== '/') return null;
  let i = slashIdx + 1;
  let inClass = false;
  let escaped = false;
  while (i < str.length) {
    const ch = str[i];
    if (escaped) {
      escaped = false;
    } else if (ch === '\\') {
      escaped = true;
    } else if (inClass) {
      if (ch === ']') inClass = false;
    } else {
      if (ch === '[') {
        inClass = true;
      } else if (ch === '/') {
        const pattern = str.slice(slashIdx + 1, i);
        let j = i + 1;
        while (j < str.length && /[a-z]/i.test(str[j])) j++;
        return { pattern, flags: str.slice(i + 1, j), endIdx: j };
      }
    }
    i++;
  }
  return null;
}

function readJsString(str, qIdx) {
  const quote = str[qIdx];
  if (quote !== "'" && quote !== '"') return null;
  let i = qIdx + 1;
  let out = '';
  while (i < str.length) {
    const ch = str[i];
    if (ch === '\\') {
      const next = str[i + 1];
      if (next === 'n') out += '\n';
      else if (next === 'r') out += '\r';
      else if (next === 't') out += '\t';
      else if (next === 'u' && /^[0-9a-fA-F]{4}$/.test(str.slice(i + 2, i + 6))) {
        out += String.fromCharCode(parseInt(str.slice(i + 2, i + 6), 16));
        i += 4;
      } else {
        out += next;
      }
      i += 2;
      continue;
    }
    if (ch === quote) {
      return { value: out, endIdx: i + 1 };
    }
    out += ch;
    i++;
  }
  return null;
}

function resolveGroupRef(token, varName, paramMap, translateGroups) {
  const trM = /^translateString\((.+)\)$/.exec(token);
  if (trM) {
    const inner = resolveGroupRef(trM[1].trim(), varName, paramMap, translateGroups);
    if (inner === null) return null;
    translateGroups.add(inner);
    return inner;
  }
  if (varName) {
    const idxM = new RegExp(`^${varName}\\[(\\d+)\\](?:\\.trim\\(\\))?$`).exec(token);
    if (idxM) {
      const n = Number(idxM[1]);
      if (n >= 1 && n <= 9) return n;
    }
  }
  if (paramMap) {
    const pM = /^([A-Za-z_$][A-Za-z0-9_$]*)(?:\.trim\(\))?$/.exec(token);
    if (pM && paramMap.has(pM[1])) {
      return paramMap.get(pM[1]);
    }
  }
  return null;
}

function parseSimpleExpr(exprRaw, varName, paramMap) {
  const expr = exprRaw.trim().replace(/;$/, '').trim();
  const translateGroups = new Set();

  // Case 1: Template literal `...${expr}...`
  if (expr.startsWith('`') && expr.endsWith('`') && !expr.slice(1, -1).includes('`')) {
    let out = '';
    let i = 1;
    while (i < expr.length - 1) {
      if (expr[i] === '\\' && i + 1 < expr.length - 1) {
        const nxt = expr[i + 1];
        if (nxt === 'n') out += '\n';
        else if (nxt === 'r') out += '\r';
        else if (nxt === 't') out += '\t';
        else out += nxt;
        i += 2;
        continue;
      }
      if (expr[i] === '$' && expr[i + 1] === '{') {
        let depth = 1;
        let j = i + 2;
        while (j < expr.length - 1 && depth > 0) {
          if (expr[j] === '{') depth++;
          else if (expr[j] === '}') depth--;
          j++;
        }
        if (depth !== 0) return null;
        const sub = expr.slice(i + 2, j - 1).trim();
        const grp = resolveGroupRef(sub, varName, paramMap, translateGroups);
        if (grp === null) return null;
        out += `$${grp}`;
        i = j;
        continue;
      }
      out += expr[i] === '$' ? '\\$' : expr[i];
      i++;
    }
    return { replacement: out, translateGroups: [...translateGroups].sort((a, b) => a - b) };
  }

  // Case 2: Concatenation of string literals and group references using `+`
  let i = 0;
  let out = '';
  while (i < expr.length) {
    while (i < expr.length && /\s/.test(expr[i])) i++;
    if (i >= expr.length) break;
    if (expr[i] === "'" || expr[i] === '"') {
      const s = readJsString(expr, i);
      if (!s) return null;
      out += s.value.replace(/\$/g, '\\$');
      i = s.endIdx;
    } else {
      const start = i;
      let depth = 0;
      while (i < expr.length) {
        const c = expr[i];
        if (c === "'" || c === '"') {
          const s = readJsString(expr, i);
          if (!s) return null;
          i = s.endIdx;
          continue;
        }
        if (c === '(' || c === '[') depth++;
        else if (c === ')' || c === ']') depth--;
        else if (c === '+' && depth === 0) break;
        i++;
      }
      const token = expr.slice(start, i).trim();
      const grp = resolveGroupRef(token, varName, paramMap, translateGroups);
      if (grp === null) return null;
      out += `$${grp}`;
    }
    while (i < expr.length && /\s/.test(expr[i])) i++;
    if (i < expr.length) {
      if (expr[i] === '+') i++;
      else return null;
    }
  }
  if (!out) return null;
  return { replacement: out, translateGroups: [...translateGroups].sort((a, b) => a - b) };
}

/**
 * Convert a JS regex pattern into a clean Java `java.util.regex.Pattern`-compatible pattern.
 */
function normalizePatternForJava(jsPattern) {
  let out = '';
  let inClass = false;
  let i = 0;
  while (i < jsPattern.length) {
    const ch = jsPattern[i];
    if (ch === '\\' && i + 1 < jsPattern.length) {
      const nxt = jsPattern[i + 1];
      if (nxt === '/') {
        // Unescape JS regex delimiter `\/` -> `/`
        out += '/';
      } else {
        out += ch + nxt;
      }
      i += 2;
      continue;
    }
    if (!inClass && ch === '[' && jsPattern.slice(i, i + 3) === '[^]') {
      // JS `[^]` (match any char incl. newline) is invalid in Java Pattern
      out += '[\\s\\S]';
      i += 3;
      continue;
    }
    if (!inClass && ch === '[') {
      inClass = true;
      out += ch;
      i++;
      continue;
    }
    if (inClass) {
      if (ch === ']') {
        inClass = false;
        out += ch;
      } else if (ch === '[') {
        // In Java regex, unescaped `[` inside a character class starts a nested class union
        out += '\\[';
      } else {
        out += ch;
      }
      i++;
      continue;
    }
    out += ch;
    i++;
  }
  return out;
}

/**
 * Count capturing groups in a regex pattern (standard JS/Java syntax).
 */
function countCapturingGroups(pattern) {
  let count = 0;
  let inClass = false;
  for (let i = 0; i < pattern.length; i++) {
    const ch = pattern[i];
    if (ch === '\\') {
      i++;
      continue;
    }
    if (inClass) {
      if (ch === ']') inClass = false;
      continue;
    }
    if (ch === '[') {
      inClass = true;
      continue;
    }
    if (ch === '(') {
      // Non-capturing: (?: ...), (?= ...), (?! ...), (?<= ...), (?<! ...), (?i: ...)
      if (pattern[i + 1] !== '?') {
        count++;
      } else if (pattern[i + 2] === '<' && pattern[i + 3] !== '=' && pattern[i + 3] !== '!') {
        // Named capturing group (?<name>...)
        count++;
      }
    }
  }
  return count;
}

/**
 * Derive minimal exact first-token bucket keys from an anchored pattern when sound,
 * otherwise fall back to the bucket keys from dom-translator.js.
 */
function deriveFirstTokenKeys(pattern, fallbackKeys) {
  if (!pattern.startsWith('^')) return fallbackKeys;
  const body = pattern.slice(1);

  // Direct literal ASCII word at start followed by boundary/space/punct/apostrophe/end
  const wordM = /^([A-Za-z]+)(?:\\s|\\b|[ :.,!?\-\/()·—'’]|\[[ \\t'’]|\$)/.exec(body);
  if (wordM) {
    return [wordM[1].toLowerCase()];
  }

  // Starts with digit token: ^\d, ^(\d, ^(?:\d, ^(?:\+?\d -> check carefully
  if (/^(?:\((?:\?:)?)?\\d/.test(body)) {
    return ['__digit__'];
  }

  // Starts with non-optional alternation group: ^(?:Foo|Bar)\s or ^(Foo|Bar)\s
  if (body.startsWith('(?:') || (body.startsWith('(') && body[1] !== '?')) {
    const startIdx = body.startsWith('(?:') ? 3 : 1;
    let depth = 1;
    let i = startIdx;
    const branches = [];
    let branchStart = startIdx;
    let inClass = false;
    while (i < body.length && depth > 0) {
      const c = body[i];
      if (c === '\\') {
        i += 2;
        continue;
      }
      if (inClass) {
        if (c === ']') inClass = false;
        i++;
        continue;
      }
      if (c === '[') inClass = true;
      else if (c === '(') depth++;
      else if (c === ')') {
        depth--;
        if (depth === 0) {
          branches.push(body.slice(branchStart, i));
          break;
        }
      } else if (c === '|' && depth === 1) {
        branches.push(body.slice(branchStart, i));
        branchStart = i + 1;
      }
      i++;
    }
    // Check the group is NOT optional (? or *)
    const afterClose = body[i + 1];
    if (depth === 0 && afterClose !== '?' && afterClose !== '*' && branches.length > 0) {
      const derived = new Set();
      let allSound = true;
      for (const br of branches) {
        const bm = /^([A-Za-z]+)(?:$|\\s|\\b|[ :.,!?\-\/()·—]|\[[ \\t])/.exec(br);
        if (bm) {
          derived.add(bm[1].toLowerCase());
        } else if (/^\\d/.test(br)) {
          derived.add('__digit__');
        } else if (/^[\u4e00-\u9fff“"'+(\[·—]/.test(br) || /^\\[+($.]/.test(br)) {
          derived.add('__other__');
        } else {
          allSound = false;
          break;
        }
      }
      if (allSound && derived.size > 0) {
        return [...derived];
      }
    }
  }

  return fallbackKeys;
}

/**
 * Sanitize replacement string: ensure every unescaped $N refers to a valid group 1..groupCount,
 * and escape any literal $ not followed by a valid group index.
 */
function sanitizeReplacement(replacement, groupCount) {
  let out = '';
  for (let i = 0; i < replacement.length; i++) {
    const ch = replacement[i];
    if (ch === '\\' && i + 1 < replacement.length && replacement[i + 1] === '$') {
      out += '\\$';
      i++;
      continue;
    }
    if (ch === '$') {
      const nxt = replacement[i + 1];
      if (nxt && nxt >= '1' && nxt <= '9') {
        const grp = Number(nxt);
        if (grp <= groupCount) {
          out += `$${grp}`;
          i++;
          continue;
        }
      }
      // Literal `$` (e.g. price `$20` or `$0`) -> escape as `\$`
      out += '\\$';
      continue;
    }
    out += ch;
  }
  return out;
}

function extractUpstreamDynamicRules(domTranslatorSource) {
  const start = domTranslatorSource.indexOf('const DYNAMIC_RULES = [');
  const end = domTranslatorSource.indexOf('const DYNAMIC_PREFIX_BUCKETS = new Map();');
  if (start === -1 || end === -1 || end <= start) {
    throw new Error('Could not locate DYNAMIC_RULES block in src/dom-translator.js');
  }

  const lines = domTranslatorSource.slice(start, end).split('\n');
  const entryStarts = [];
  for (let i = 0; i < lines.length; i++) {
    if (/^    \[(\[|null)/.test(lines[i])) {
      entryStarts.push(i);
    }
  }

  const extracted = [];

  for (let idx = 0; idx < entryStarts.length; idx++) {
    const s = entryStarts[idx];
    const e = idx + 1 < entryStarts.length ? entryStarts[idx + 1] : lines.length;
    const chunk = lines.slice(s, e).join('\n');
    const firstLine = lines[s];
    const keysMatch = firstLine.match(/^    \[(null|\[[^\]]*\])/);
    if (!keysMatch) continue;

    let bucketKeys = null;
    if (keysMatch[1] !== 'null') {
      try {
        bucketKeys = JSON.parse(keysMatch[1]);
      } catch {
        continue;
      }
    }

    // Pattern A: (_rx = /.../.exec(trimmed)) followed by applyAnchoredMatch, IIFE, or simple concat
    let pos = 0;
    let foundAny = false;
    while (true) {
      const mIdx = chunk.indexOf('(_rx = /', pos);
      if (mIdx === -1) break;
      const rx = readRegexLiteral(chunk, mIdx + 7);
      if (!rx) {
        pos = mIdx + 8;
        continue;
      }
      pos = rx.endIdx;
      const after = chunk.slice(rx.endIdx, rx.endIdx + 550);
      if (!after.startsWith('.exec(trimmed)')) continue;

      // A1: applyAnchoredMatch(_rx, '...')
      const appM = /^\.exec\(trimmed\)\)\)\s*\{\s*const\s+fixed\s*=\s*applyAnchoredMatch\(_rx,\s*/.exec(after);
      if (appM) {
        const sObj = readJsString(after, appM[0].length);
        if (sObj && after.slice(sObj.endIdx).trimStart().startsWith(')')) {
          extracted.push({
            keys: deriveFirstTokenKeys(rx.pattern, bucketKeys),
            pattern: rx.pattern,
            flags: rx.flags,
            replacement: sObj.value,
            translateGroups: [],
          });
          foundAny = true;
          continue;
        }
      }

      // A2: const fixed = ((_m, a, b) => <simple>).apply(null, _rx);  OR  const fixed = <simple>;
      const dirM = /^\.exec\(trimmed\)\)\)\s*\{\s*const\s+fixed\s*=\s*([^\n]+);/.exec(after);
      if (dirM) {
        const rhs = dirM[1].trim();
        const iifeM = /^\(\(\s*([A-Za-z0-9_$,\s]+)\s*\)\s*=>\s*(.+)\)\.apply\(null,\s*_rx\)$/.exec(rhs);
        if (iifeM) {
          const params = iifeM[1].split(',').map((p) => p.trim());
          const pMap = new Map();
          for (let pi = 1; pi < params.length; pi++) pMap.set(params[pi], pi);
          const parsed = parseSimpleExpr(iifeM[2], null, pMap);
          if (parsed) {
            extracted.push({
              keys: deriveFirstTokenKeys(rx.pattern, bucketKeys),
              pattern: rx.pattern,
              flags: rx.flags,
              replacement: parsed.replacement,
              translateGroups: parsed.translateGroups,
            });
            foundAny = true;
            continue;
          }
        } else {
          const parsed = parseSimpleExpr(rhs, '_rx', null);
          if (parsed) {
            extracted.push({
              keys: deriveFirstTokenKeys(rx.pattern, bucketKeys),
              pattern: rx.pattern,
              flags: rx.flags,
              replacement: parsed.replacement,
              translateGroups: parsed.translateGroups,
            });
            foundAny = true;
            continue;
          }
        }
      }
    }
    if (foundAny) continue;

    // Pattern B: const m = /.../.exec(trimmed); if (m) { const fixed = <simple>; }
    const varExecRe = /const\s+([A-Za-z_$][A-Za-z0-9_$]*)\s*=\s*\//g;
    let vmMatch;
    while ((vmMatch = varExecRe.exec(chunk)) !== null) {
      const vName = vmMatch[1];
      const rx = readRegexLiteral(chunk, vmMatch.index + vmMatch[0].length - 1);
      if (!rx) continue;
      const after = chunk.slice(rx.endIdx, rx.endIdx + 450);
      const reAfter = new RegExp(
        `^\\.exec\\(trimmed\\);\\s*if\\s*\\(${vName}\\)\\s*\\{\\s*const\\s+fixed\\s*=\\s*([^\\n]+);`,
      );
      const am = reAfter.exec(after);
      if (am) {
        const parsed = parseSimpleExpr(am[1], vName, null);
        if (parsed) {
          extracted.push({
            keys: deriveFirstTokenKeys(rx.pattern, bucketKeys),
            pattern: rx.pattern,
            flags: rx.flags,
            replacement: parsed.replacement,
            translateGroups: parsed.translateGroups,
          });
          foundAny = true;
        }
      }
    }
    if (foundAny) continue;

    // Pattern C: const fixed = trimmed.replace(/.../, "..." | (_m, a) => <simple>);
    // Skip if outer guard contains a negative lookahead that differs from the replace regex
    if (/\(\?!WSL:/.test(chunk)) continue;

    const repRe = /(?:const|let)\s+fixed\s*=\s*trimmed\.replace\(\//g;
    let rm;
    while ((rm = repRe.exec(chunk)) !== null) {
      const rx = readRegexLiteral(chunk, rm.index + rm[0].length - 1);
      if (!rx) continue;
      const after = chunk.slice(rx.endIdx, rx.endIdx + 450).trimStart();
      if (!after.startsWith(',')) continue;
      const argStr = after.slice(1).trimStart();
      if (argStr[0] === "'" || argStr[0] === '"') {
        const sObj = readJsString(argStr, 0);
        if (sObj && argStr.slice(sObj.endIdx).trimStart().startsWith(')')) {
          extracted.push({
            keys: deriveFirstTokenKeys(rx.pattern, bucketKeys),
            pattern: rx.pattern,
            flags: rx.flags,
            replacement: sObj.value,
            translateGroups: [],
          });
          foundAny = true;
        }
      } else {
        const fnM = /^\(\s*([A-Za-z0-9_$,\s]+)\s*\)\s*=>\s*([^\n]+?)\)\s*;/.exec(argStr);
        if (fnM) {
          const params = fnM[1].split(',').map((p) => p.trim());
          const pMap = new Map();
          for (let pi = 1; pi < params.length; pi++) pMap.set(params[pi], pi);
          const parsed = parseSimpleExpr(fnM[2], null, pMap);
          if (parsed) {
            extracted.push({
              keys: deriveFirstTokenKeys(rx.pattern, bucketKeys),
              pattern: rx.pattern,
              flags: rx.flags,
              replacement: parsed.replacement,
              translateGroups: parsed.translateGroups,
            });
            foundAny = true;
          }
        }
      }
    }
  }

  return extracted;
}

// ============================================================================
// 8. Quality & Polarity Auditors
// ============================================================================
function assertZeroPolarityInversions(entries, label) {
  const issues = [];
  for (const [k, v] of entries) {
    // Allow/Approve/Accept/Enable should never flip to 拒绝/禁止/不允许/停用
    if (
      /^(?:\^)?(?:Allow|Approve|Accept|Enable)\b/i.test(k) &&
      /(?:拒绝|禁止|不允许|停用|禁用)/.test(v) &&
      !/(?:Deny|Reject|Disallow|Disable|not|don't|never|without|unless|prevent|conflict|blocked|error|fail)/i.test(k)
    ) {
      issues.push(`[${label}] ALLOW->DENY suspect: ${k} => ${v}`);
    }
    // Deny/Reject/Disallow/Disable/Block should never flip to 允许/批准/启用
    if (
      /^(?:\^)?(?:Deny|Reject|Disallow|Disable|Block)\b/i.test(k) &&
      /(?:^允许|^批准|^启用|^接受)/.test(v)
    ) {
      issues.push(`[${label}] DENY->ALLOW suspect: ${k} => ${v}`);
    }
  }
  if (issues.length > 0) {
    throw new Error(`Polarity inversion check failed:\n${issues.join('\n')}`);
  }
}

function buildDynamicRulesPayload(curated, upstreamExtracted) {
  const seen = new Set();
  const finalRules = [];

  const allCandidates = [...curated, ...upstreamExtracted];
  for (const raw of allCandidates) {
    const pattern = normalizePatternForJava(raw.pattern);
    if (!pattern.startsWith('^') || !pattern.endsWith('$')) continue;
    // Reject JS-only syntax that cannot compile in Java Pattern
    if (/\\u\{|\\p\{/.test(pattern)) continue;

    // Validate in Node RegExp first
    const flags = raw.flags && raw.flags.includes('i') ? 'i' : '';
    try {
      new RegExp(pattern, flags);
    } catch {
      continue;
    }

    const groupCount = countCapturingGroups(pattern);
    const replacement = sanitizeReplacement(raw.replacement, groupCount);
    if (!replacement || !/[\u4e00-\u9fff]/.test(replacement)) continue;

    const translateGroups = (raw.translateGroups || []).filter(
      (g) => Number.isInteger(g) && g >= 1 && g <= groupCount,
    );

    const dedupKey = `${flags}::${pattern.toLowerCase()}`;
    if (seen.has(dedupKey)) continue;
    seen.add(dedupKey);

    let keys = null;
    if (Array.isArray(raw.keys) && raw.keys.length > 0) {
      keys = [...new Set(raw.keys.map((k) => String(k).toLowerCase()))];
    }

    finalRules.push({
      id: `r_${String(finalRules.length + 1).padStart(4, '0')}`,
      keys,
      pattern,
      flags,
      replacement,
      translateGroups,
    });
  }

  assertZeroPolarityInversions(
    finalRules.map((r) => [r.pattern, r.replacement]),
    'dynamic-rules',
  );

  return {
    version: '1.0.0',
    rules: finalRules,
  };
}

function sortObjectKeys(obj) {
  const sorted = {};
  for (const k of Object.keys(obj).sort((a, b) => (a < b ? -1 : a > b ? 1 : 0))) {
    sorted[k] = obj[k];
  }
  return sorted;
}

// ============================================================================
// 9. Main Sync Pipeline
// ============================================================================
async function main() {
  console.log(`[sync] Downloading MIT-licensed upstream files from ${UPSTREAM_REPO}@${UPSTREAM_BRANCH}...`);

  const [licenseText, packageJsonText, dictionaryJsText, domTranslatorJsText] = await Promise.all([
    fetchUpstreamFile('LICENSE'),
    fetchUpstreamFile('package.json'),
    fetchUpstreamFile('src/dictionary.js'),
    fetchUpstreamFile('src/dom-translator.js'),
  ]);

  const upstreamPkg = JSON.parse(packageJsonText);
  const upstreamVersion = String(upstreamPkg.version || 'unknown');
  const upstreamCommit = resolveUpstreamCommit();

  console.log(`[sync] Upstream version=${upstreamVersion}, commit=${upstreamCommit}`);

  // 1. Extract Windows base dictionary & coreWords safely via vm sandbox
  const { dictionary: winDict, coreWords: winCoreWords } = extractDictionaryModule(dictionaryJsText);
  const windowsBaseSorted = sortObjectKeys(winDict);

  // 2. Build mobile-zh-CN.json (sorted, audited)
  const mobileSorted = sortObjectKeys(MOBILE_ZH_CN);
  assertZeroPolarityInversions(Object.entries(mobileSorted), 'mobile-zh-CN');
  assertZeroPolarityInversions(Object.entries(windowsBaseSorted), 'windows-base-zh-CN');

  // 3. Merge Windows coreWords + curated Android core words, excluding blocklisted keywords
  const mergedCore = { ...winCoreWords, ...CURATED_ANDROID_CORE_WORDS };
  for (const excluded of EXCLUDED_CORE_WORDS) {
    delete mergedCore[excluded];
  }
  const coreWordsSorted = sortObjectKeys(mergedCore);
  assertZeroPolarityInversions(Object.entries(coreWordsSorted), 'core-words');

  // 4. Extract portable dynamic rules from src/dom-translator.js and merge with curated rules
  const upstreamExtractedRules = extractUpstreamDynamicRules(domTranslatorJsText);
  const dynamicRulesPayload = buildDynamicRulesPayload(CURATED_DYNAMIC_RULES, upstreamExtractedRules);

  // 5. Build corpus-meta.json
  const corpusMeta = {
    upstreamRepo: UPSTREAM_REPO,
    upstreamCommit,
    upstreamVersion,
    syncedAt: new Date().toISOString(),
    windowsEntries: Object.keys(windowsBaseSorted).length,
    mobileEntries: Object.keys(mobileSorted).length,
    coreWords: Object.keys(coreWordsSorted).length,
    dynamicRules: dynamicRulesPayload.rules.length,
  };

  // 6. Write all JSON assets
  await mkdir(DICT_DIR, { recursive: true });

  await Promise.all([
    writeFile(
      path.join(DICT_DIR, 'windows-base-zh-CN.json'),
      `${JSON.stringify(windowsBaseSorted, null, 2)}\n`,
      'utf8',
    ),
    writeFile(
      path.join(DICT_DIR, 'mobile-zh-CN.json'),
      `${JSON.stringify(mobileSorted, null, 2)}\n`,
      'utf8',
    ),
    writeFile(
      path.join(DICT_DIR, 'core-words.json'),
      `${JSON.stringify(coreWordsSorted, null, 2)}\n`,
      'utf8',
    ),
    writeFile(
      path.join(DICT_DIR, 'dynamic-rules.json'),
      `${JSON.stringify(dynamicRulesPayload, null, 2)}\n`,
      'utf8',
    ),
    writeFile(
      path.join(DICT_DIR, 'corpus-meta.json'),
      `${JSON.stringify(corpusMeta, null, 2)}\n`,
      'utf8',
    ),
  ]);

  // 7. Write THIRD_PARTY_LICENSES.md with verbatim upstream MIT license & provenance
  const thirdPartyMd = `# Third-Party Licenses & Corpus Attribution

This project (**Antigravity Android ZH**) builds upon MIT-licensed Chinese localization dictionaries and portable dynamic translation rules from the open-source community project below.

## 1. Antigravity Chinese Localization (Windows / Desktop Community Corpus)

- **Repository**: https://github.com/${UPSTREAM_REPO}
- **License**: MIT License
- **Synced Version**: \`${upstreamVersion}\`
- **Synced Commit**: \`${upstreamCommit}\`
- **Files Consumed (MIT-licensed source files ONLY)**:
  - \`LICENSE\`
  - \`package.json\`
  - \`src/dictionary.js\` → transformed into \`app/src/main/assets/dict/windows-base-zh-CN.json\` and merged into \`app/src/main/assets/dict/core-words.json\`
  - \`src/dom-translator.js\` → portable regex rules extracted into \`app/src/main/assets/dict/dynamic-rules.json\`
- **Clean-room notice**: No proprietary application binaries, \`extracted/\` dumps, or \`app.asar.ready\` archives are downloaded, referenced, or bundled.

### Verbatim Upstream License

\`\`\`text
${licenseText.trim()}
\`\`\`

## 2. Original Android Localization Assets

The following assets and extensions were authored specifically for **Antigravity Android ZH** (\`com.antigravity.zh\`) targeting Google Antigravity for Android (\`com.google.android.apps.antigravity\`):

- \`app/src/main/assets/dict/mobile-zh-CN.json\` (${corpusMeta.mobileEntries} Android-tailored entries & full-English UI overrides)
- Curated Android UI vocabulary expansion in \`app/src/main/assets/dict/core-words.json\` (${corpusMeta.coreWords} total entries after excluding short/ambiguous keywords)
- Curated mobile & desktop parameterized rules in \`app/src/main/assets/dict/dynamic-rules.json\` (${CURATED_DYNAMIC_RULES.length} curated + ${corpusMeta.dynamicRules - CURATED_DYNAMIC_RULES.length} portable upstream rules = ${corpusMeta.dynamicRules} total)
`;

  await writeFile(path.join(PROJECT_ROOT, 'THIRD_PARTY_LICENSES.md'), thirdPartyMd, 'utf8');

  console.log('[sync] Completed successfully!');
  console.log(JSON.stringify(corpusMeta, null, 2));
}

main().catch((err) => {
  console.error('[sync] ERROR:', err);
  process.exit(1);
});
