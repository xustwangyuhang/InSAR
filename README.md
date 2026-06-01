# InSAR形变监测可视化大屏系统

这是按方案文档落地的可部署版本：Vue 3 大屏前端、Spring Boot REST 后端、MySQL SQL 数据库脚本、文件上传与 CSV 入库、风险统计和预警记录。

## 目录

- `backend/`：Spring Boot API，包含登录认证、项目管理、GeoTIFF/DEM 元数据、CSV 导入、点位时序、仪表盘统计和预警接口。
- `frontend/`：Vue 3 + Element Plus + OpenLayers + ECharts 前端。
- `database/insar_mysql.sql`：可直接导入的 MySQL 数据库文件，包含表结构、索引、外键和演示数据。
- `docker-compose.yml`：生产部署入口，包含 MySQL、后端和 Nginx 前端。

## 默认账号

- 超级管理员：`admin / admin123`
- 管理员：`manager / admin123`
- 用户：`viewer / admin123`

角色菜单：

- `SUPERADMIN`：全部菜单、用户权限管理。
- `ADMIN`：默认项目、成果、DEM、点位、预警管理，可由超级管理员调整菜单。
- `USER`：默认可视化大屏、点位和预警查询，可由超级管理员调整菜单。

## 一键部署

1. 复制环境变量文件：

```bash
cp .env.example .env
```

2. 修改 `.env` 中的 `MYSQL_ROOT_PASSWORD`、`MYSQL_PASSWORD`、`JWT_SECRET`。

3. 启动：

```bash
docker compose up -d --build
```

4. 浏览器访问：

```text
http://服务器IP/
```

MySQL 首次启动会自动导入 `database/insar_mysql.sql`。

## 手动导入 SQL

```bash
mysql -uroot -p < database/insar_mysql.sql
```

## 本地开发

前端：

```bash
cd frontend
npm install
npm run dev
```

后端需要 Maven 和 MySQL：

```bash
cd backend
mvn spring-boot:run
```

默认后端读取：

```text
DB_URL=jdbc:mysql://localhost:3306/insar_monitor
DB_USERNAME=insar
DB_PASSWORD=insar123456
```

## CSV字段

支持完整字段：

```csv
point_code,point_name,lon,lat,elevation,obs_date,los_deformation,vertical_deformation,cumulative_deformation,velocity,coherence
```

也支持简化字段：

```csv
point_code,lon,lat,obs_date,deformation
```

## SQL下载

前端右上角和大屏页面都提供 `下载SQL` 按钮，下载文件来自：

```text
frontend/public/downloads/insar_mysql.sql
```
