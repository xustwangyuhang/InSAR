import { getWidth, getTopLeft } from 'ol/extent'
import TileLayer from 'ol/layer/Tile'
import { get as getProjection } from 'ol/proj'
import WMTS from 'ol/source/WMTS'
import WMTSTileGrid from 'ol/tilegrid/WMTS'

export const TIANDITU_IMAGE_C_URL = 'http://t0.tianditu.gov.cn/img_c/wmts?tk=869183d671cdf7159814d5326dc8bb42'
export const TIANDITU_BOUNDARY_C_URL = 'http://t0.tianditu.gov.cn/ibo_c/wmts?tk=869183d671cdf7159814d5326dc8bb42'
export const TIANDITU_ROAD_C_URL = 'http://t0.tianditu.gov.cn/cia_c/wmts?tk=869183d671cdf7159814d5326dc8bb42'

function createTiandituLayer({ url, layer, opacity = 1, visible = true, zIndex = 0 }) {
  const projection = getProjection('EPSG:4326')
  const projectionExtent = projection.getExtent()
  const size = getWidth(projectionExtent) / 256
  const maxZoom = 18
  const matrixIds = []
  const resolutions = []

  for (let z = 1; z <= maxZoom; z += 1) {
    matrixIds.push(String(z))
    resolutions.push(size / Math.pow(2, z))
  }

  return new TileLayer({
    opacity,
    visible,
    zIndex,
    source: new WMTS({
      url,
      layer,
      matrixSet: 'c',
      format: 'tiles',
      style: 'default',
      projection,
      wrapX: true,
      tileGrid: new WMTSTileGrid({
        origin: getTopLeft(projectionExtent),
        resolutions,
        matrixIds
      })
    })
  })
}

export function createTiandituImageLayer(options = {}) {
  return createTiandituLayer({
    url: TIANDITU_IMAGE_C_URL,
    layer: 'img',
    ...options
  })
}

export function createTiandituBoundaryLayer(options = {}) {
  return createTiandituLayer({
    url: TIANDITU_BOUNDARY_C_URL,
    layer: 'ibo',
    zIndex: 1,
    visible: false,
    ...options
  })
}

export function createTiandituRoadLayer(options = {}) {
  return createTiandituLayer({
    url: TIANDITU_ROAD_C_URL,
    layer: 'cia',
    opacity: 0.92,
    zIndex: 2,
    visible: false,
    ...options
  })
}
