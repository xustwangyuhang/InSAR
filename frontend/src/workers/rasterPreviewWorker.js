import { fromUrl } from 'geotiff'

self.onmessage = async (event) => {
  const { requestId, url, itemExtent, maxSize = 512 } = event.data || {}
  try {
    if (!requestId || !url) throw new Error('Missing raster preview request data')
    const tiff = await fromUrl(url)
    const baseImage = await tiff.getImage()
    const extent = isGeographicExtent(itemExtent) ? itemExtent : sampleExtentForImage(baseImage)
    if (!extent) throw new Error('GeoTIFF has no geographic extent')

    const previewSource = await selectRasterPreviewImage(tiff, baseImage)
    const image = previewSource.image
    const size = previewRasterSize(image.getWidth(), image.getHeight(), maxSize)
    const imageNoData = Number(image.getGDALNoData?.())
    const baseNoData = Number(baseImage.getGDALNoData?.())
    const noData = Number.isFinite(imageNoData) ? imageNoData : (Number.isFinite(baseNoData) ? baseNoData : null)
    const values = await readPreview(image, size)
    const pixels = buildRasterPreviewPixels(values, size.width, size.height, noData)
    if (!pixels) throw new Error('GeoTIFF has no finite raster values')

    self.postMessage({
      requestId,
      ok: true,
      width: size.width,
      height: size.height,
      extent,
      pixels: pixels.buffer
    }, [pixels.buffer])
  } catch (error) {
    self.postMessage({
      requestId,
      ok: false,
      error: error?.message || 'Raster preview failed'
    })
  }
}

async function selectRasterPreviewImage(tiff, baseImage) {
  let selected = baseImage
  let hasOverview = false
  let imageCount = 1
  try {
    imageCount = await tiff.getImageCount()
  } catch {
    imageCount = 1
  }
  for (let index = 1; index < imageCount; index += 1) {
    const candidate = await tiff.getImage(index)
    if (Math.max(candidate.getWidth(), candidate.getHeight()) < Math.max(selected.getWidth(), selected.getHeight())) {
      selected = candidate
      hasOverview = true
    }
  }
  return { image: selected, hasOverview }
}

function readPreview(image, size) {
  return image.readRasters({
    samples: [0],
    interleave: true,
    width: size.width,
    height: size.height,
    resampleMethod: 'bilinear',
  })
}

function sampleExtentForImage(image) {
  try {
    const imageExtent = image.getBoundingBox()
    if (isGeographicExtent(imageExtent)) return imageExtent
  } catch {
    return null
  }
  return null
}

function previewRasterSize(width, height, maxSize) {
  const safeWidth = Math.max(1, Number(width) || 1)
  const safeHeight = Math.max(1, Number(height) || 1)
  const scale = Math.min(1, maxSize / Math.max(safeWidth, safeHeight))
  return {
    width: Math.max(1, Math.round(safeWidth * scale)),
    height: Math.max(1, Math.round(safeHeight * scale))
  }
}

function buildRasterPreviewPixels(values, width, height, noData) {
  if (!values?.length || width <= 0 || height <= 0) return null
  const stats = []
  const stride = Math.max(1, Math.floor(values.length / 50000))
  for (let index = 0; index < values.length; index += stride) {
    const value = normalizeRasterValue(values[index], noData)
    if (Number.isFinite(value)) stats.push(value)
  }
  if (!stats.length) return null

  stats.sort((a, b) => a - b)
  const low = percentile(stats, 0.02)
  let high = percentile(stats, 0.98)
  if (!Number.isFinite(low) || !Number.isFinite(high)) return null
  if (high <= low) high = low + 1

  const pixels = new Uint8ClampedArray(width * height * 4)
  const range = high - low
  for (let index = 0; index < width * height; index += 1) {
    const target = index * 4
    const value = normalizeRasterValue(values[index], noData)
    if (!Number.isFinite(value)) {
      pixels[target + 3] = 0
      continue
    }
    const ratio = Math.max(0, Math.min(1, (value - low) / range))
    const gray = Math.round(ratio * 255)
    pixels[target] = gray
    pixels[target + 1] = gray
    pixels[target + 2] = gray
    pixels[target + 3] = 205
  }
  return pixels
}

function normalizeRasterValue(value, noData) {
  const number = Number(value)
  if (!Number.isFinite(number) || Math.abs(number) > 1e30) return null
  if (Number.isFinite(noData) && Math.abs(number - noData) < 1e-9) return null
  return number
}

function percentile(sortedValues, ratio) {
  if (!sortedValues.length) return null
  const index = Math.max(0, Math.min(sortedValues.length - 1, Math.round((sortedValues.length - 1) * ratio)))
  return sortedValues[index]
}

function isGeographicExtent(extent) {
  if (!Array.isArray(extent) || extent.length !== 4 || !extent.every(Number.isFinite)) return false
  const [minX, minY, maxX, maxY] = extent
  return minX >= -180 && maxX <= 180 && minY >= -90 && maxY <= 90 && minX < maxX && minY < maxY
}
