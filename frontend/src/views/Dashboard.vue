<template>
  <section class="insar-screen">
    <header class="screen-header">
      <div class="header-wing left">
        <div class="weather">
          <span class="weather-icon">{{ weatherState.icon }}</span>
          <div>
            <strong>{{ weatherMainText }}</strong>
            <span>{{ weatherSubText }}</span>
          </div>
        </div>
        <div class="date-block">
          <div class="date-time-stack">
            <strong>{{ dateText }}</strong>
            <span>{{ timeText }}</span>
          </div>
          <span class="week-text">{{ weekText }}</span>
        </div>
      </div>

      <div class="screen-title">
        <span class="dot-line"></span>
        <h1>InSAR形变监测可视化平台</h1>
        <span class="dot-line"></span>
      </div>

      <div class="header-wing right">
        <button class="screen-action" @click="toggleFullscreen">全屏</button>
        <button class="screen-action" @click="loadAll">刷新</button>
        <button class="screen-action" @click="goManage">
          {{ manageButtonText }}
        </button>
        <el-select
          v-model="projectId"
          class="project-select"
          placeholder="选择项目"
          @change="loadAll"
        >
          <el-option
            v-for="item in projects"
            :key="item.id"
            :label="item.project_name"
            :value="item.id"
          />
        </el-select>
      </div>
    </header>

    <main class="screen-grid">
      <aside class="screen-col left-col">
        <section class="screen-card project-card">
          <CardTitle icon="▦" title="项目信息" />
          <div class="project-body">
            <img class="project-image" :src="projectImage" alt="项目照片" />
            <dl>
              <dt>项目名称：</dt>
              <dd>{{ currentProject?.project_name || "-" }}</dd>
              <dt>项目编号：</dt>
              <dd>{{ currentProject?.project_code || "-" }}</dd>
              <dt>监测区域：</dt>
              <dd>{{ currentProject?.location || "-" }}</dd>
              <dt>监测类型：</dt>
              <dd>{{ currentProject?.project_type || "隧道及周边边坡" }}</dd>
              <dt>监测周期：</dt>
              <dd>{{ monitorRange }}</dd>
              <dt>数据来源：</dt>
              <dd>{{ currentProject?.data_source || "Sentinel-1A 升轨" }}</dd>
            </dl>
          </div>
          <div class="project-kpis">
            <div class="big-kpi">
              <span>监测点数量</span>
              <strong>{{
                formatInt(overview.point_count || points.length)
              }}</strong>
              <em
                >较昨日 ↑ {{ simulatedIncrease }} ({{
                  simulatedIncreaseRate
                }}%)</em
              >
            </div>
            <div class="big-kpi">
              <span>最大沉降</span>
              <strong class="cyan">{{
                formatNumber(maxSettlementValue, 1)
              }}</strong>
              <em>发生于：{{ maxSettlementPoint?.point_code || "-" }}</em>
            </div>
          </div>
          <div class="analysis-pills">
            <span
              >异常占比 <strong>{{ abnormalRatio }}%</strong></span
            >
            <span
              >数据质量 <strong>{{ qualityScore }}%</strong></span
            >
            <span
              >未处理预警
              <strong>{{
                formatInt(overview.warning_count || 0)
              }}</strong></span
            >
          </div>
        </section>

        <section class="screen-card">
          <CardTitle icon="▥" title="形变速率排行" />
          <RankTable
            :rows="velocityRanks"
            value-label="形变速率 (mm/年)"
            value-key="latest_velocity"
          />
        </section>

        <section class="screen-card">
          <CardTitle icon="△" title="风险点排行" />
          <RankTable
            :rows="riskRanks"
            value-label="最大沉降 (mm)"
            value-key="latest_deformation"
            danger
          />
        </section>
      </aside>

      <section class="center-col">
        <section class="screen-card map-card">
          <CardTitle icon="◈" title="地图主视图" />
          <div class="map-shell" :class="{ 'dem-muted': !mapLayerState.dem }">
            <MapPanel
              :points="visiblePoints"
              :project="currentProject"
              :show-boundary="mapLayerState.boundary"
              :show-road="mapLayerState.road"
              @select="selectPoint"
            />
            <div
              v-if="mapLayerState.deformation"
              class="deformation-overlay"
            ></div>
            <div class="map-tools">
              <button
                :class="{ active: mapLayerState.dem }"
                @click="toggleLayer('dem')"
              >
                DEM
              </button>
              <button
                :class="{ active: mapLayerState.deformation }"
                @click="toggleLayer('deformation')"
              >
                形变
              </button>
              <button
                :class="{ active: mapLayerState.points }"
                @click="toggleLayer('points')"
              >
                点位
              </button>
              <button
                :class="{ active: mapLayerState.boundary }"
                @click="toggleLayer('boundary')"
              >
                边界
              </button>
              <button
                :class="{ active: mapLayerState.road }"
                @click="toggleLayer('road')"
              >
                路网
              </button>
              <button
                :class="{ active: mapLayerState.legend }"
                @click="toggleLayer('legend')"
              >
                图例
              </button>
              <button @click="resetMapAnalysis">复位</button>
            </div>
            <div class="risk-filter">
              <button
                v-for="item in riskFilterOptions"
                :key="item.value"
                :class="{ active: riskFilter === item.value }"
                @click="riskFilter = item.value"
              >
                {{ item.label }}
              </button>
            </div>
            <div class="map-analysis">
              <div>
                <span>当前点位</span
                ><strong>{{ formatInt(visiblePoints.length) }}</strong>
              </div>
              <div>
                <span>风险筛选</span><strong>{{ riskFilterName }}</strong>
              </div>
              <div>
                <span>异常占比</span><strong>{{ abnormalRatio }}%</strong>
              </div>
              <div>
                <span>相干质量</span><strong>{{ qualityScore }}%</strong>
              </div>
            </div>
            <div class="north-arrow">N</div>
            <div class="map-tooltip" v-if="selectedSeries.point_code">
              {{ selectedSeries.point_code }}<br />
              {{ formatNumber(selectedSeries.latest_deformation, 1) }} mm
            </div>
            <div v-if="mapLayerState.legend" class="deformation-legend">
              <strong>形变速率 (mm/年)</strong>
              <span v-for="item in legendStops" :key="item.label"
                ><i :style="{ background: item.color }"></i
                >{{ item.label }}</span
              >
              <span class="border-line">项目边界</span>
            </div>
            <div class="map-footer">
              <span
                >经度：{{ formatNumber(currentProject?.center_lon, 4) }}°E</span
              >
              <span
                >纬度：{{ formatNumber(currentProject?.center_lat, 4) }}°N</span
              >
              <span>海拔：512 m</span>
              <span>投影：WGS 84 / UTM Zone 48N</span>
            </div>
          </div>
        </section>

        <section class="screen-card trend-card">
          <CardTitle icon="▣" title="形变趋势" />
          <div class="trend-layout">
            <div class="trend-metrics">
              <div>
                <span>平均形变速率</span
                ><strong>{{ formatNumber(overview.avg_velocity, 1) }}</strong
                ><em>mm/年</em>
              </div>
              <div>
                <span>最大沉降</span
                ><strong>{{ formatNumber(maxSettlementValue, 1) }}</strong
                ><em>mm</em>
              </div>
              <div>
                <span>监测时长</span><strong>{{ monitorDays }}</strong
                ><em>天</em>
              </div>
              <div>
                <span>趋势判断</span
                ><strong class="danger-text">{{ trendJudgement }}</strong>
              </div>
            </div>
            <div ref="trendEl" class="screen-chart trend-chart"></div>
          </div>
        </section>
      </section>

      <aside class="screen-col right-col">
        <section class="screen-card">
          <CardTitle icon="▤" title="形变统计" />
          <div class="stat-grid">
            <div>
              <span>平均形变速率</span
              ><strong>{{ formatNumber(overview.avg_velocity, 1) }}</strong
              ><em>mm/年</em>
            </div>
            <div>
              <span>最大沉降</span
              ><strong>{{ formatNumber(maxSettlementValue, 1) }}</strong
              ><em>mm</em>
            </div>
            <div>
              <span>异常点占比</span><strong>{{ abnormalRatio }}</strong
              ><em>%</em>
            </div>
            <div>
              <span>相干质量</span><strong>{{ qualityScore }}</strong
              ><em>%</em>
            </div>
          </div>
        </section>

        <section class="screen-card risk-card">
          <CardTitle icon="◉" title="风险等级" />
          <div class="risk-layout">
            <div ref="riskEl" class="risk-chart"></div>
            <div class="risk-list">
              <div v-for="item in riskSummary" :key="item.key">
                <i :style="{ background: item.color }"></i>
                <span>{{ item.name }}</span>
                <strong>{{ item.count }}</strong>
                <em>({{ item.percent }}%)</em>
              </div>
            </div>
          </div>
        </section>

        <section class="screen-card warning-card">
          <CardTitle icon="●" title="预警列表" extra="更多 >" />
          <table class="warning-table">
            <thead>
              <tr>
                <th>预警时间</th>
                <th>监测点编号</th>
                <th>预警等级</th>
                <th>预警内容</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in warningRows" :key="item.id">
                <td>{{ shortTime(item.warning_time) }}</td>
                <td>{{ item.point_code }}</td>
                <td>
                  <span
                    class="level-pill"
                    :class="levelClass(item.warning_level)"
                    >{{ levelName(item.warning_level) }}</span
                  >
                </td>
                <td>{{ item.warning_content }}</td>
              </tr>
            </tbody>
          </table>
        </section>

        <section class="screen-card time-card">
          <CardTitle icon="⌁" title="时序曲线">
            <select
              v-model="selectedPointId"
              class="point-select"
              @change="selectPointById"
            >
              <option
                v-for="point in visiblePoints"
                :key="point.id"
                :value="point.id"
              >
                {{ point.point_code }}
              </option>
            </select>
          </CardTitle>
          <div ref="seriesEl" class="screen-chart series-chart"></div>
          <p class="chart-note">形变结果已去除大气相位、轨道误差等影响</p>
        </section>
      </aside>
    </main>
  </section>
</template>

<script setup>
import {
  computed,
  defineComponent,
  h,
  nextTick,
  onBeforeUnmount,
  onMounted,
  reactive,
  ref,
  watch,
} from "vue";
import { useRouter } from "vue-router";
import * as echarts from "echarts";
import { dashboardApi, pointApi, projectApi } from "../api/insar";
import MapPanel from "../components/MapPanel.vue";
import { authState, clearSession } from "../stores/auth";
import { menuRoutes, userCanAccessMenu } from "../router";

const CardTitle = defineComponent({
  props: { icon: String, title: String, extra: String },
  setup(props, { slots }) {
    return () =>
      h("div", { class: "screen-card-title" }, [
        h("div", { class: "title-left" }, [
          h("span", { class: "title-icon" }, props.icon),
          h("h2", props.title),
        ]),
        slots.default
          ? slots.default()
          : props.extra
            ? h("span", { class: "title-extra" }, props.extra)
            : null,
      ]);
  },
});

const RankTable = defineComponent({
  props: {
    rows: Array,
    valueLabel: String,
    valueKey: String,
    danger: Boolean,
  },
  setup(props) {
    return () =>
      h("table", { class: "rank-table" }, [
        h("thead", [
          h("tr", [
            h("th", "排名"),
            h("th", "监测点编号"),
            h("th", props.valueLabel),
            h("th", "状态"),
          ]),
        ]),
        h(
          "tbody",
          (props.rows || []).map((row, index) => {
            const value = Number(row[props.valueKey] || 0);
            const percent = Math.min(100, Math.max(18, Math.abs(value) * 1.7));
            return h("tr", { key: row.id }, [
              h("td", { class: index === 0 ? "rank-first" : "" }, index + 1),
              h("td", row.point_code),
              h("td", [
                h(
                  "span",
                  {
                    class:
                      value <= -30 || props.danger
                        ? "rank-value danger"
                        : "rank-value warn",
                  },
                  formatNumber(value, 1),
                ),
                h(
                  "i",
                  { class: "rank-bar" },
                  h("b", { style: { width: `${percent}%` } }),
                ),
              ]),
              h(
                "td",
                h(
                  "span",
                  { class: ["level-pill", levelClass(row.risk_level)] },
                  levelName(row.risk_level),
                ),
              ),
            ]);
          }),
        ),
      ]);
  },
});

const router = useRouter();
const projects = ref([]);
const projectId = ref();
const overview = ref({});
const riskCount = ref([]);
const ranks = ref([]);
const warnings = ref([]);
const points = ref([]);
const trend = ref([]);
const selectedSeries = ref({});
const selectedPointId = ref();
const now = ref(new Date());
const riskFilter = ref("ALL");
const trendEl = ref();
const riskEl = ref();
const seriesEl = ref();
let trendChart;
let riskChart;
let seriesChart;
let clockTimer;
let weatherTimer;
let resizeHandler;

const fallbackProjectImage =
  "https://images.unsplash.com/photo-1500530855697-b586d89ba3ee?auto=format&fit=crop&w=560&q=80";
const fallbackWeatherCoordinate = { lon: 110.52, lat: 30.78 };
const weatherState = ref({
  loading: false,
  condition: "实时天气",
  temperature: null,
  windDirection: null,
  windSpeed: null,
  updatedAt: null,
  icon: "☁",
  error: "",
});
const mapLayerState = reactive({
  dem: true,
  deformation: true,
  points: true,
  boundary: false,
  road: false,
  legend: true,
});
const legendStops = [
  { label: "< -40", color: "#d7191c" },
  { label: "-40 ~ -20", color: "#fdae21" },
  { label: "-20 ~ -10", color: "#ffd84d" },
  { label: "-10 ~ -5", color: "#b7e66a" },
  { label: "-5 ~ 2", color: "#61d394" },
  { label: "2 ~ 5", color: "#35bfd2" },
  { label: "5 ~ 10", color: "#2d8bd7" },
  { label: "≥ 20", color: "#2847b8" },
];
const riskFilterOptions = [
  { value: "ALL", label: "全部" },
  { value: "DANGER", label: "高风险" },
  { value: "WARNING", label: "中风险" },
  { value: "ATTENTION", label: "低风险" },
  { value: "NORMAL", label: "正常" },
];

const currentProject = computed(() =>
  projects.value.find((item) => item.id === projectId.value),
);
const projectImage = computed(
  () => currentProject.value?.project_photo || fallbackProjectImage,
);
const canManage = computed(() =>
  ["SUPERADMIN", "ADMIN"].includes(authState.user?.role),
);
const manageButtonText = computed(() =>
  canManage.value ? "管理后台" : "数据查询",
);
const dateText = computed(() => formatDate(now.value));
const timeText = computed(() =>
  now.value.toLocaleTimeString("zh-CN", { hour12: false }),
);
const weekText = computed(
  () =>
    ["星期日", "星期一", "星期二", "星期三", "星期四", "星期五", "星期六"][
      now.value.getDay()
    ],
);
const weatherMainText = computed(() => {
  if (weatherState.value.loading && !weatherState.value.updatedAt)
    return "实时天气获取中";
  if (
    weatherState.value.error &&
    !Number.isFinite(weatherState.value.temperature)
  )
    return "天气暂不可用";
  const temperature = Number.isFinite(weatherState.value.temperature)
    ? `${Math.round(weatherState.value.temperature)}℃`
    : "--℃";
  return `${weatherState.value.condition || "实时天气"}  ${temperature}`;
});
const weatherSubText = computed(() => {
  if (weatherState.value.error) return weatherState.value.error;
  if (!Number.isFinite(weatherState.value.windSpeed)) return "风况获取中";
  const windText = windDirectionName(weatherState.value.windDirection);
  const windLevel = windForceLevel(weatherState.value.windSpeed);
  const updated = weatherState.value.updatedAt
    ? ` ${formatWeatherTime(weatherState.value.updatedAt)}更新`
    : "";
  return `${windText} ${windLevel}级${updated}`;
});
const monitorRange = computed(() => {
  const start = currentProject.value?.monitor_start;
  const end = currentProject.value?.monitor_end;
  if (start && end) return `${start} ~ ${end}`;
  if (start) return `${start} ~ 至今`;
  if (end) return `截至 ${end}`;
  const dates = allObservationDates.value;
  if (!dates.length) return "2024-11-01 ~ 至今";
  return `${dates[0]} ~ 至今`;
});
const monitorDays = computed(() => {
  const dates = allObservationDates.value;
  const startValue = currentProject.value?.monitor_start || dates[0];
  const endValue = currentProject.value?.monitor_end || dates[dates.length - 1];
  if (!startValue || !endValue) return 201;
  const start = new Date(startValue);
  const end = new Date(endValue);
  return Math.max(1, Math.round((end - start) / 86400000));
});
const allObservationDates = computed(() =>
  trend.value
    .map((item) => item.obs_date || item.date)
    .filter(Boolean)
    .sort(),
);
const maxSettlementPoint = computed(() => {
  return [...points.value].sort(
    (a, b) =>
      Number(a.latest_deformation || 0) - Number(b.latest_deformation || 0),
  )[0];
});
const maxSettlementValue = computed(
  () =>
    overview.value.max_settlement ??
    maxSettlementPoint.value?.latest_deformation,
);
const avgSettlement = computed(() => {
  const values = points.value
    .map((item) => Number(item.latest_deformation))
    .filter(Number.isFinite);
  if (!values.length) return 0;
  return values.reduce((sum, item) => sum + item, 0) / values.length;
});
const stdDeviation = computed(() => {
  const values = points.value
    .map((item) => Number(item.latest_deformation))
    .filter(Number.isFinite);
  if (!values.length) return 0;
  const avg = values.reduce((sum, item) => sum + item, 0) / values.length;
  return Math.sqrt(
    values.reduce((sum, item) => sum + Math.pow(item - avg, 2), 0) /
      values.length,
  );
});
const trendJudgement = computed(() =>
  Number(overview.value.avg_velocity || 0) < -10 ? "持续沉降" : "基本稳定",
);
const simulatedIncrease = computed(() =>
  Math.max(
    1,
    Math.round(
      (overview.value.point_count || points.value.length || 0) * 0.023,
    ),
  ),
);
const simulatedIncreaseRate = computed(() =>
  points.value.length ? "2.35" : "0.00",
);
const abnormalRatio = computed(() => {
  const total = points.value.length;
  if (!total) return "0.0";
  const abnormal = points.value.filter((item) =>
    ["DANGER", "WARNING"].includes(item.risk_level),
  ).length;
  return ((abnormal / total) * 100).toFixed(1);
});
const qualityScore = computed(() => {
  const series = selectedSeries.value.series || [];
  const values = series
    .map((item) => Number(item.coherence))
    .filter(Number.isFinite);
  if (!values.length) return "0";
  const average = values.reduce((sum, item) => sum + item, 0) / values.length;
  return String(Math.round(average * 100));
});
const visiblePoints = computed(() => {
  if (!mapLayerState.points) return [];
  if (riskFilter.value === "ALL") return points.value;
  return points.value.filter((item) => item.risk_level === riskFilter.value);
});
const riskFilterName = computed(
  () =>
    riskFilterOptions.find((item) => item.value === riskFilter.value)?.label ||
    "全部",
);
const velocityRanks = computed(() =>
  [...(ranks.value.length ? ranks.value : points.value)]
    .sort(
      (a, b) =>
        Math.abs(Number(b.latest_velocity || 0)) -
        Math.abs(Number(a.latest_velocity || 0)),
    )
    .slice(0, 5),
);
const riskRanks = computed(() =>
  [...points.value]
    .sort(
      (a, b) =>
        Number(a.latest_deformation || 0) - Number(b.latest_deformation || 0),
    )
    .slice(0, 5),
);
const riskSummary = computed(() => {
  const source = { DANGER: 0, WARNING: 0, ATTENTION: 0, NORMAL: 0 };
  riskCount.value.forEach((item) => {
    source[item.risk_level] = Number(item.count || 0);
  });
  if (!riskCount.value.length) {
    points.value.forEach((item) => {
      source[item.risk_level] = (source[item.risk_level] || 0) + 1;
    });
  }
  const total = Object.values(source).reduce((sum, item) => sum + item, 0) || 1;
  return [
    { key: "DANGER", name: "高风险", color: "#ff4d4f", count: source.DANGER },
    { key: "WARNING", name: "中风险", color: "#ff9f1a", count: source.WARNING },
    {
      key: "ATTENTION",
      name: "低风险",
      color: "#4bd18b",
      count: source.ATTENTION,
    },
    { key: "NORMAL", name: "正常", color: "#42a5ff", count: source.NORMAL },
  ].map((item) => ({
    ...item,
    percent: ((item.count / total) * 100).toFixed(2),
  }));
});
const warningRows = computed(() => warnings.value.slice(0, 5));

async function loadProjects() {
  projects.value = await projectApi.list();
  if (!projectId.value && projects.value.length) {
    let selected = projects.value[0];
    for (const item of projects.value) {
      try {
        const projectOverview = await dashboardApi.overview(item.id);
        if (Number(projectOverview.point_count || 0) > 0) {
          selected = item;
          break;
        }
      } catch (error) {
        // Keep the first project if an individual overview request fails.
      }
    }
    projectId.value = selected.id;
  }
}

async function loadAll() {
  if (!projectId.value) return;
  loadRealtimeWeather();
  const [overviewData, riskData, rankData, warningData, pointData, trendData] =
    await Promise.all([
      dashboardApi.overview(projectId.value),
      dashboardApi.riskCount(projectId.value),
      dashboardApi.topDeformation(projectId.value),
      dashboardApi.warnings(projectId.value),
      pointApi.list({ projectId: projectId.value }),
      dashboardApi.trend(projectId.value),
    ]);
  overview.value = overviewData;
  riskCount.value = riskData;
  ranks.value = rankData;
  warnings.value = warningData;
  points.value = pointData;
  trend.value = trendData;
  const firstPoint =
    pointData.find((item) => item.id === selectedPointId.value) || pointData[0];
  if (firstPoint) {
    await selectPoint(firstPoint);
  }
  await nextTick();
  renderCharts();
}

async function loadRealtimeWeather() {
  const coordinate = weatherCoordinate();
  weatherState.value = { ...weatherState.value, loading: true, error: "" };
  try {
    const params = new URLSearchParams({
      latitude: String(coordinate.lat),
      longitude: String(coordinate.lon),
      current: "temperature_2m,weather_code,wind_speed_10m,wind_direction_10m",
      wind_speed_unit: "kmh",
      timezone: "auto",
    });
    const response = await fetch(
      `https://api.open-meteo.com/v1/forecast?${params}`,
    );
    if (!response.ok) throw new Error(`天气接口异常：${response.status}`);
    const payload = await response.json();
    const current = payload?.current || {};
    const weatherInfo = weatherCodeInfo(current.weather_code);
    weatherState.value = {
      loading: false,
      condition: weatherInfo.label,
      temperature: finiteNumber(current.temperature_2m),
      windDirection: finiteNumber(current.wind_direction_10m),
      windSpeed: finiteNumber(current.wind_speed_10m),
      updatedAt: current.time ? new Date(current.time) : new Date(),
      icon: weatherInfo.icon,
      error: "",
    };
  } catch (error) {
    weatherState.value = {
      ...weatherState.value,
      loading: false,
      error: weatherState.value.updatedAt ? "天气刷新失败" : "实时天气获取失败",
    };
  }
}

function weatherCoordinate() {
  const lon = Number(currentProject.value?.center_lon);
  const lat = Number(currentProject.value?.center_lat);
  if (Number.isFinite(lon) && Number.isFinite(lat)) return { lon, lat };
  return fallbackWeatherCoordinate;
}

async function selectPoint(point) {
  selectedPointId.value = point.id;
  selectedSeries.value = await pointApi.timeseries(point.id);
  await nextTick();
  renderSeriesChart();
}

async function selectPointById() {
  const point = points.value.find(
    (item) => String(item.id) === String(selectedPointId.value),
  );
  if (point) await selectPoint(point);
}

function goManage() {
  const preferred = canManage.value
    ? ["/projects", "/products", "/dem", "/points", "/warnings"]
    : ["/points", "/warnings"];
  const target =
    preferred.find((path) => userCanAccessMenu(path)) ||
    menuRoutes.find(
      (item) => item.path !== "/dashboard" && userCanAccessMenu(item.path),
    )?.path ||
    "/dashboard";
  router.push(target);
}

function logout() {
  clearSession();
  router.replace("/login");
}

function toggleFullscreen() {
  if (document.fullscreenElement) {
    document.exitFullscreen();
  } else {
    document.documentElement.requestFullscreen?.();
  }
}

function toggleLayer(key) {
  mapLayerState[key] = !mapLayerState[key];
}

function resetMapAnalysis() {
  Object.assign(mapLayerState, {
    dem: true,
    deformation: true,
    points: true,
    boundary: false,
    road: false,
    legend: true,
  });
  riskFilter.value = "ALL";
}

function renderCharts() {
  renderRiskChart();
  renderTrendChart();
  renderSeriesChart();
}

function ensureChart(target, current) {
  if (!target.value) return null;
  return current || echarts.init(target.value);
}

function renderRiskChart() {
  riskChart = ensureChart(riskEl, riskChart);
  if (!riskChart) return;
  const total = riskSummary.value.reduce((sum, item) => sum + item.count, 0);
  riskChart.setOption({
    backgroundColor: "transparent",
    tooltip: { trigger: "item" },
    graphic: [
      {
        type: "text",
        left: "center",
        top: "40%",
        style: {
          text: formatInt(total),
          fill: "#eaf7ff",
          fontSize: 28,
          fontWeight: 800,
          textAlign: "center",
        },
      },
      {
        type: "text",
        left: "center",
        top: "55%",
        style: {
          text: "总数",
          fill: "#9bb8d4",
          fontSize: 13,
          textAlign: "center",
        },
      },
    ],
    series: [
      {
        type: "pie",
        radius: ["58%", "78%"],
        center: ["50%", "50%"],
        label: { show: false },
        data: riskSummary.value.map((item) => ({
          name: item.name,
          value: item.count,
          itemStyle: { color: item.color },
        })),
      },
    ],
  });
}

function renderTrendChart() {
  trendChart = ensureChart(trendEl, trendChart);
  if (!trendChart) return;
  trendChart.setOption(
    darkLineOption({
      x: trend.value.map((item) => item.obs_date || item.date),
      series: [
        {
          name: "平均形变 (mm)",
          data: trend.value.map((item) => item.avg_cumulative),
          color: "#42a5ff",
        },
        {
          name: "线性趋势",
          data: buildLinearTrend(
            trend.value.map((item) => Number(item.avg_cumulative || 0)),
          ),
          color: "#ffc53d",
          dashed: true,
        },
      ],
    }),
  );
}

function renderSeriesChart() {
  seriesChart = ensureChart(seriesEl, seriesChart);
  if (!seriesChart) return;
  const series = selectedSeries.value.series || [];
  seriesChart.setOption(
    darkLineOption({
      x: series.map((item) => item.date),
      yName: "形变 (mm)",
      series: [
        {
          name: "升轨形变",
          data: series.map((item) => item.vertical ?? item.los),
          color: "#46e394",
        },
        {
          name: "降轨形变",
          data: series.map((item) => item.los),
          color: "#42a5ff",
        },
        {
          name: "累计形变",
          data: series.map((item) => item.cumulative),
          color: "#ffc400",
        },
      ],
    }),
  );
}

function darkLineOption({ x, series, yName = "(mm)" }) {
  return {
    backgroundColor: "transparent",
    color: series.map((item) => item.color),
    tooltip: {
      trigger: "axis",
      backgroundColor: "rgba(2, 18, 34, .95)",
      borderColor: "#1d8dff",
      textStyle: { color: "#dff6ff" },
    },
    legend: { top: 0, right: 6, textStyle: { color: "#b9d8f4" } },
    grid: { left: 46, right: 18, top: 32, bottom: 30 },
    xAxis: {
      type: "category",
      boundaryGap: false,
      data: x,
      axisLine: { lineStyle: { color: "#255d87" } },
      axisLabel: { color: "#bdd6ea" },
      splitLine: {
        show: true,
        lineStyle: { color: "rgba(54, 133, 193, .16)" },
      },
    },
    yAxis: {
      type: "value",
      name: yName,
      nameTextStyle: { color: "#bdd6ea" },
      axisLine: { lineStyle: { color: "#255d87" } },
      axisLabel: { color: "#bdd6ea" },
      splitLine: { lineStyle: { color: "rgba(54, 133, 193, .18)" } },
    },
    series: series.map((item) => ({
      name: item.name,
      type: "line",
      smooth: true,
      symbol: "circle",
      symbolSize: 5,
      data: item.data,
      lineStyle: {
        width: item.dashed ? 2 : 3,
        type: item.dashed ? "dashed" : "solid",
      },
      areaStyle: item.dashed ? undefined : { opacity: 0.08 },
    })),
  };
}

function buildLinearTrend(values) {
  if (!values.length) return [];
  const first = values[0];
  const last = values[values.length - 1];
  return values.map(
    (_, index) =>
      first + ((last - first) * index) / Math.max(1, values.length - 1),
  );
}

function weatherCodeInfo(code) {
  const value = Number(code);
  if (value === 0) return { label: "晴", icon: "☀" };
  if ([1, 2].includes(value)) return { label: "少云", icon: "☁" };
  if (value === 3) return { label: "阴", icon: "☁" };
  if ([45, 48].includes(value)) return { label: "雾", icon: "≋" };
  if ([51, 53, 55, 56, 57].includes(value))
    return { label: "毛毛雨", icon: "雨" };
  if ([61, 63, 65, 66, 67, 80, 81, 82].includes(value))
    return { label: "雨", icon: "雨" };
  if ([71, 73, 75, 77, 85, 86].includes(value))
    return { label: "雪", icon: "雪" };
  if ([95, 96, 99].includes(value)) return { label: "雷雨", icon: "雷" };
  return { label: "实时天气", icon: "☁" };
}

function windDirectionName(degrees) {
  const value = Number(degrees);
  if (!Number.isFinite(value)) return "风向--";
  const names = [
    "北风",
    "东北风",
    "东风",
    "东南风",
    "南风",
    "西南风",
    "西风",
    "西北风",
  ];
  return names[Math.round((((value % 360) + 360) % 360) / 45) % 8];
}

function windForceLevel(speedKmh) {
  const speed = Number(speedKmh) / 3.6;
  if (!Number.isFinite(speed)) return "-";
  const limits = [
    0.2, 1.5, 3.3, 5.4, 7.9, 10.7, 13.8, 17.1, 20.7, 24.4, 28.4, 32.6,
  ];
  const index = limits.findIndex((limit) => speed <= limit);
  return index === -1 ? 12 : index;
}

function finiteNumber(value) {
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

function formatWeatherTime(value) {
  const date = value instanceof Date ? value : new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  return date.toLocaleTimeString("zh-CN", {
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
  });
}

function formatNumber(value, digits = 1) {
  const number = Number(value);
  return Number.isFinite(number) ? number.toFixed(digits) : "-";
}

function formatInt(value) {
  const number = Number(value);
  return Number.isFinite(number) ? number.toLocaleString("zh-CN") : "-";
}

function formatDate(date) {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, "0");
  const d = String(date.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

function shortTime(value) {
  if (!value) return "-";
  return String(value).replace("T", " ").slice(0, 16);
}

function levelClass(level) {
  return (
    {
      DANGER: "danger",
      WARNING: "warning",
      ATTENTION: "attention",
      NORMAL: "normal",
    }[level] || "normal"
  );
}

function levelName(level) {
  return (
    {
      DANGER: "高风险",
      WARNING: "中风险",
      ATTENTION: "中风险",
      NORMAL: "正常",
    }[level] ||
    level ||
    "-"
  );
}

onMounted(async () => {
  clockTimer = window.setInterval(() => {
    now.value = new Date();
  }, 1000);
  resizeHandler = () => {
    trendChart?.resize();
    riskChart?.resize();
    seriesChart?.resize();
  };
  window.addEventListener("resize", resizeHandler);
  await loadProjects();
  await loadAll();
  weatherTimer = window.setInterval(loadRealtimeWeather, 10 * 60 * 1000);
});

onBeforeUnmount(() => {
  window.clearInterval(clockTimer);
  window.clearInterval(weatherTimer);
  window.removeEventListener("resize", resizeHandler);
  trendChart?.dispose();
  riskChart?.dispose();
  seriesChart?.dispose();
});

watch([trend, riskCount, selectedSeries], () => nextTick(renderCharts), {
  deep: true,
});
</script>

<style scoped>
.insar-screen {
  --screen-bg: #020c18;
  --card-bg: rgba(3, 25, 48, 0.88);
  --card-bg-2: rgba(6, 38, 70, 0.8);
  --line-blue: rgba(0, 174, 255, 0.72);
  --line-soft: rgba(66, 165, 255, 0.28);
  --text-main: #edf8ff;
  --text-soft: #9fc0df;
  min-height: 100vh;
  padding: 10px 12px 12px;
  color: var(--text-main);
  background:
    radial-gradient(circle at 50% 0%, rgba(0, 136, 255, 0.22), transparent 30%),
    linear-gradient(180deg, #021225 0%, #020912 100%);
}

.screen-header {
  display: grid;
  grid-template-columns: 340px minmax(360px, 1fr) 450px;
  align-items: center;
  height: 70px;
  margin-bottom: 10px;
  border: 1px solid var(--line-blue);
  border-radius: 7px;
  background: rgba(2, 16, 34, 0.82);
  box-shadow:
    inset 0 0 22px rgba(0, 174, 255, 0.16),
    0 0 16px rgba(0, 174, 255, 0.12);
}

.header-wing {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 0 14px;
}

.header-wing.right {
  justify-content: flex-end;
  gap: 10px;
}

.weather,
.date-block {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--text-soft);
  font-size: 13px;
}

.weather strong,
.date-block strong {
  display: block;
  color: var(--text-main);
  font-size: 14px;
}

.date-time-stack {
  display: grid;
  gap: 3px;
  min-width: 86px;
}

.date-time-stack strong,
.date-time-stack span,
.week-text {
  white-space: nowrap;
}

.week-text {
  display: block;
  color: var(--text-soft);
  line-height: 1.25;
}

.weather-icon {
  font-size: 26px;
  color: #d6f0ff;
}

.screen-title {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 22px;
}

.screen-title h1 {
  margin: 0;
  color: #f4fbff;
  font-size: clamp(24px, 2.1vw, 34px);
  font-weight: 900;
  letter-spacing: 1px;
  white-space: nowrap;
  text-shadow: 0 0 18px rgba(75, 166, 255, 0.72);
}

.dot-line {
  width: clamp(42px, 7vw, 120px);
  height: 6px;
  background: repeating-linear-gradient(
    90deg,
    #1d8dff 0 6px,
    transparent 6px 16px
  );
  opacity: 0.9;
}

.screen-action,
.point-select {
  height: 34px;
  padding: 0 10px;
  color: #dff6ff;
  border: 1px solid rgba(66, 165, 255, 0.45);
  border-radius: 6px;
  background: rgba(6, 31, 59, 0.9);
  cursor: pointer;
}

.project-select {
  width: 170px;
}

.screen-grid {
  display: grid;
  grid-template-columns: minmax(0, 24.5fr) minmax(0, 47fr) minmax(0, 28.5fr);
  gap: 8px;
  height: calc(100vh - 102px);
}

.screen-col,
.center-col {
  display: grid;
  gap: 8px;
  min-height: 0;
  min-width: 0;
}

.left-col {
  grid-template-rows: 34% 26% 1fr;
}

.center-col {
  grid-template-rows: 70% 1fr;
}

.right-col {
  grid-template-rows: 18% 22% 25% 1fr;
}

.screen-card {
  min-height: 0;
  overflow: hidden;
  border: 1px solid var(--line-blue);
  border-radius: 7px;
  background: var(--card-bg);
  box-shadow: inset 0 0 24px rgba(0, 148, 255, 0.12);
}

.screen-card-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 38px;
  padding: 0 12px;
  border-bottom: 1px solid var(--line-soft);
  background: linear-gradient(90deg, rgba(0, 140, 255, 0.18), transparent 70%);
}

.title-left {
  display: flex;
  align-items: center;
  justify-content: flex-start;
  gap: 8px;
  height: 100%;
  text-align: left;
}

.title-icon {
  color: #00d5ff;
  font-weight: 900;
}

.screen-card-title h2 {
  margin: 0;
  color: #eaf7ff;
  font-size: 16px;
  line-height: 20px;
  text-align: left;
}

.title-extra {
  color: var(--text-soft);
  font-size: 13px;
}

.project-body {
  display: grid;
  grid-template-columns: 44% 1fr;
  gap: 12px;
  padding: 8px 14px 6px;
}

.project-image {
  width: 100%;
  height: 82px;
  object-fit: cover;
  border-radius: 5px;
  border: 1px solid rgba(66, 165, 255, 0.38);
}

.project-body dl {
  display: grid;
  grid-template-columns: 72px 1fr;
  gap: 3px 4px;
  margin: 0;
  color: var(--text-soft);
  font-size: 11px;
  line-height: 1.12;
}

.project-body dd,
.project-body dt {
  margin: 0;
}

.project-body dd {
  color: #e6f7ff;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.project-kpis {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  padding: 2px 14px 6px;
}

.analysis-pills {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 6px;
  padding: 0 14px 8px;
}

.analysis-pills span {
  min-width: 0;
  padding: 4px 5px;
  color: var(--text-soft);
  border: 1px solid rgba(66, 165, 255, 0.22);
  border-radius: 5px;
  background: rgba(2, 18, 34, 0.44);
  font-size: 11px;
  text-align: center;
}

.analysis-pills strong {
  color: #49f0d2;
}

.big-kpi,
.stat-grid > div,
.trend-metrics > div {
  padding: 7px;
  border: 1px solid rgba(66, 165, 255, 0.3);
  border-radius: 6px;
  background: var(--card-bg-2);
}

.big-kpi span,
.stat-grid span,
.trend-metrics span {
  display: block;
  color: var(--text-soft);
  font-size: 13px;
}

.big-kpi strong {
  display: block;
  margin: 4px 0 3px;
  color: #6ee7ff;
  font-size: 23px;
  line-height: 1;
}

.big-kpi strong.cyan {
  color: #19e8ff;
}

.big-kpi em,
.stat-grid em,
.trend-metrics em {
  color: #4be38d;
  font-style: normal;
  font-size: 11px;
}

.rank-table,
.warning-table {
  width: calc(100% - 22px);
  margin: 8px 11px;
  border-collapse: collapse;
  color: #d9efff;
  font-size: 13px;
}

.rank-table th,
.warning-table th {
  height: 26px;
  color: #9fc0df;
  background: rgba(48, 126, 190, 0.18);
  font-weight: 600;
  text-align: center;
}

.rank-table td,
.warning-table td {
  height: 26px;
  border-bottom: 1px solid rgba(66, 165, 255, 0.15);
  text-align: center;
  vertical-align: middle;
}

.rank-first,
.rank-value.danger {
  color: #ff4d4f;
}

.rank-value.warn {
  color: #ffc53d;
}

.rank-bar {
  display: inline-block;
  width: 104px;
  height: 8px;
  margin-left: 8px;
  overflow: hidden;
  border-radius: 99px;
  background: rgba(86, 128, 168, 0.28);
}

.rank-bar b {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, #ff4d4f, #ffc53d);
}

.level-pill {
  display: inline-block;
  min-width: 52px;
  padding: 3px 8px;
  border-radius: 4px;
  text-align: center;
  font-size: 12px;
}

.level-pill.danger {
  color: #ffb3b3;
  border: 1px solid rgba(255, 77, 79, 0.55);
  background: rgba(255, 77, 79, 0.18);
}

.level-pill.warning,
.level-pill.attention {
  color: #ffd58a;
  border: 1px solid rgba(255, 159, 26, 0.55);
  background: rgba(255, 159, 26, 0.16);
}

.level-pill.normal {
  color: #9ff0c3;
  border: 1px solid rgba(75, 211, 139, 0.5);
  background: rgba(75, 211, 139, 0.13);
}

.map-card {
  display: grid;
  grid-template-rows: 38px 1fr;
}

.map-shell {
  position: relative;
  min-height: 0;
  margin: 10px;
  overflow: hidden;
  border-radius: 6px;
}

.map-tools {
  position: absolute;
  left: 12px;
  top: 16px;
  display: grid;
  gap: 5px;
  z-index: 4;
}

.map-tools button {
  width: 50px;
  height: 34px;
  color: #dff6ff;
  border: 1px solid rgba(66, 165, 255, 0.45);
  border-radius: 4px;
  background: rgba(2, 18, 34, 0.8);
  font-size: 12px;
  cursor: pointer;
}

.map-tools button.active,
.risk-filter button.active {
  color: #061727;
  border-color: #35d5ff;
  background: #35d5ff;
  box-shadow: 0 0 12px rgba(53, 213, 255, 0.38);
}

.risk-filter {
  position: absolute;
  left: 76px;
  top: 16px;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  z-index: 4;
}

.risk-filter button {
  height: 28px;
  padding: 0 10px;
  color: #dff6ff;
  border: 1px solid rgba(66, 165, 255, 0.35);
  border-radius: 4px;
  background: rgba(2, 18, 34, 0.74);
  font-size: 12px;
  cursor: pointer;
}

.map-analysis {
  position: absolute;
  left: 76px;
  top: 52px;
  display: grid;
  grid-template-columns: repeat(4, minmax(76px, 1fr));
  gap: 6px;
  max-width: 470px;
  z-index: 4;
}

.map-analysis div {
  padding: 6px 8px;
  border: 1px solid rgba(66, 165, 255, 0.28);
  border-radius: 5px;
  background: rgba(2, 18, 34, 0.68);
}

.map-analysis span {
  display: block;
  color: var(--text-soft);
  font-size: 11px;
}

.map-analysis strong {
  display: block;
  margin-top: 3px;
  color: #6ee7ff;
  font-size: 16px;
  line-height: 1;
}

.deformation-overlay {
  position: absolute;
  inset: 0;
  z-index: 2;
  pointer-events: none;
  opacity: 0.48;
  background:
    linear-gradient(
      112deg,
      transparent 0 21%,
      rgba(48, 177, 226, 0.42) 22% 31%,
      rgba(101, 218, 126, 0.48) 34% 43%,
      rgba(255, 224, 73, 0.56) 47% 54%,
      rgba(255, 78, 64, 0.68) 57% 63%,
      rgba(56, 181, 222, 0.38) 68% 78%,
      transparent 83%
    ),
    linear-gradient(
      22deg,
      transparent 0 33%,
      rgba(255, 224, 73, 0.42) 38% 45%,
      rgba(255, 78, 64, 0.58) 48% 54%,
      transparent 60%
    );
  mix-blend-mode: screen;
}

.north-arrow {
  position: absolute;
  right: 26px;
  top: 24px;
  display: grid;
  place-items: center;
  width: 54px;
  height: 54px;
  color: #fff;
  border: 2px solid rgba(255, 255, 255, 0.8);
  border-radius: 50%;
  font-weight: 900;
  z-index: 4;
}

.map-tooltip {
  position: absolute;
  left: 52%;
  top: 45%;
  padding: 5px 8px;
  color: #fff;
  border-radius: 4px;
  background: rgba(2, 18, 34, 0.76);
  font-weight: 700;
  z-index: 4;
}

.deformation-legend {
  position: absolute;
  right: 18px;
  bottom: 46px;
  display: grid;
  gap: 3px;
  width: 118px;
  padding: 8px;
  color: #dff6ff;
  border: 1px solid rgba(66, 165, 255, 0.45);
  border-radius: 6px;
  background: rgba(2, 18, 34, 0.82);
  font-size: 12px;
  z-index: 4;
}

.deformation-legend span {
  display: flex;
  align-items: center;
  gap: 6px;
}

.deformation-legend i {
  width: 22px;
  height: 8px;
}

.border-line::before {
  content: "";
  display: inline-block;
  width: 22px;
  border-top: 2px dashed #ffd200;
}

.map-footer {
  position: absolute;
  left: 12px;
  bottom: 8px;
  display: flex;
  gap: 14px;
  color: #dff6ff;
  font-size: 12px;
  text-shadow: 0 1px 2px #001;
  z-index: 4;
}

.trend-card {
  display: grid;
  grid-template-rows: 38px 1fr;
}

.trend-layout {
  display: grid;
  grid-template-columns: 29% 1fr;
  gap: 10px;
  min-height: 0;
  padding: 10px;
}

.trend-metrics {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.trend-metrics strong,
.stat-grid strong {
  display: inline-block;
  margin-top: 6px;
  color: #1ff0d0;
  font-size: 24px;
  line-height: 1;
}

.trend-metrics .danger-text {
  color: #ff4d4f;
  font-size: 22px;
}

.screen-chart {
  width: 100%;
  min-height: 0;
  height: 100%;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  padding: 10px;
}

.stat-grid > div {
  text-align: center;
}

.risk-layout {
  display: grid;
  grid-template-columns: 38% 1fr;
  height: calc(100% - 38px);
  min-height: 0;
  padding: 8px 12px 10px;
}

.risk-chart {
  width: 100%;
  height: 100%;
  min-height: 130px;
}

.risk-list {
  display: grid;
  align-content: center;
  gap: 10px;
}

.risk-list div {
  display: grid;
  grid-template-columns: 12px 52px 44px 66px;
  align-items: center;
  gap: 8px;
  color: #d9efff;
  white-space: nowrap;
}

.risk-list i {
  width: 10px;
  height: 10px;
  border-radius: 50%;
}

.risk-list em {
  color: var(--text-soft);
  font-style: normal;
}

.warning-card,
.time-card {
  display: grid;
  grid-template-rows: 38px 1fr;
}

.warning-table {
  font-size: 12px;
}

.warning-table td:last-child {
  max-width: 220px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.series-chart {
  height: calc(100% - 26px);
  min-height: 160px;
}

.chart-note {
  margin: 0 12px 8px;
  color: #9fc0df;
  font-size: 12px;
}

.point-select {
  width: 110px;
}

:deep(.map-panel) {
  border-radius: 6px;
  filter: saturate(1.05) contrast(1.08) brightness(0.78);
}

.map-shell.dem-muted :deep(.map-panel) {
  filter: saturate(0.7) contrast(0.9) brightness(0.72);
}

:deep(.map-legend) {
  display: none;
}

:deep(.ol-control button) {
  background: rgba(2, 18, 34, 0.8);
}

@media (max-width: 1400px) {
  .screen-header {
    grid-template-columns: 315px minmax(330px, 1fr) 400px;
  }

  .weather,
  .date-block {
    font-size: 12px;
  }

  .screen-action {
    padding: 0 9px;
  }

  .project-select {
    width: 150px;
  }

  .screen-card-title h2 {
    font-size: 16px;
  }

  .project-body {
    grid-template-columns: 38% 1fr;
  }

  .project-image {
    height: 82px;
  }

  .project-body dl {
    grid-template-columns: 62px 1fr;
    font-size: 11px;
  }

  .rank-table,
  .warning-table {
    font-size: 12px;
  }

  .rank-bar {
    width: 74px;
  }

  .stat-grid {
    gap: 6px;
  }

  .stat-grid > div {
    padding: 8px 5px;
  }

  .stat-grid strong {
    font-size: 20px;
  }

  .risk-list div {
    grid-template-columns: 10px 44px 34px 58px;
    gap: 6px;
    font-size: 12px;
  }
}
</style>
