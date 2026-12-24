/*
 * Copyright (c) 2026 Jannis Scheibe <jannis@tadris.de>
 *
 * This file is part of FitoTrack
 *
 * FitoTrack is free software: you can redistribute it and/or modify
 *     it under the terms of the GNU General Public License as published by
 *     the Free Software Foundation, either version 3 of the License, or
 *     (at your option) any later version.
 *
 *     FitoTrack is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *     GNU General Public License for more details.
 *
 *     You should have received a copy of the GNU General Public License
 *     along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package de.tadris.fitness.ui.map

import android.app.Activity
import android.content.res.Configuration
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.documentfile.provider.DocumentFile
import de.tadris.fitness.Instance
import de.tadris.fitness.ui.map.tilesource.HumanitarianTileSource
import de.tadris.fitness.ui.map.tilesource.MapnikTileSource
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.rendertheme.ContentRenderTheme
import org.mapsforge.map.android.util.AndroidUtil
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.datastore.MultiMapDataStore
import org.mapsforge.map.layer.cache.TileCache
import org.mapsforge.map.layer.download.TileDownloadLayer
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.model.DisplayModel
import org.mapsforge.map.reader.MapFile
import org.mapsforge.map.rendertheme.XmlRenderTheme
import org.mapsforge.map.rendertheme.XmlRenderThemeMenuCallback
import org.mapsforge.map.rendertheme.ZipRenderTheme
import org.mapsforge.map.rendertheme.ZipXmlThemeResourceProvider
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream

class MapManager(private val activity: Activity) {

    private val userPreferences = Instance.getInstance(activity).userPreferences
    private val contentResolver = activity.contentResolver
    private val darkModeEnabled = when (userPreferences.mapTheme) {
        "dark" -> true
        "auto" -> activity.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        else -> false
    }

    private lateinit var mapView: MapView
    private lateinit var tileCache: TileCache

    fun setupMap(): MapView {
        mapView = MapView(activity)
        initMapProvider(activity)
        mapView.setBuiltInZoomControls(false)
        mapView.setZoomLevel(18.toByte())
        if (darkModeEnabled) {
            mapView.model.displayModel.backgroundColor = DARK_MODE_BACKGROUND_COLOR
        }
        Thread {
            handleSetupLayersThread()
        }.start()
        return mapView
    }

    fun refreshOfflineLayer(mapView: MapView) {
        this.mapView = mapView
        initTileCache(false)
        mapView.layerManager.layers.remove(0)
        setupOfflineMap()
    }

    private fun handleSetupLayersThread() {
        val chosenTileLayer = userPreferences.mapStyle
        val isOffline = chosenTileLayer.startsWith("offline")
        initTileCache(!isOffline)
        if (isOffline) {
            setupOfflineMap()
        } else {
            setupOnlineMap(chosenTileLayer)
        }
        sync { mapView.layerManager.redrawLayers() }
    }

    private var offlineZoomMaxFromData: Byte = 0

    // 记录离线地图包自身支持的最大缩放层级，多份地图取最大值
    private fun rememberOfflineZoomMax(mapFile: MapFile) {
        try {
            val zoomMax = mapFile.mapFileInfo.zoomLevelMax
            Log.i(TAG, "离线地图包最大层级: $zoomMax")
            if (zoomMax > offlineZoomMaxFromData) {
                offlineZoomMaxFromData = zoomMax
            }
        } catch (e: Exception) {
            Log.w(TAG, "读取离线地图层级失败", e)
        }
    }

    private fun initTileCache(persistent: Boolean) {
        val cacheId = userPreferences.mapStyle + if (darkModeEnabled) "-dark" else ""
        tileCache = AndroidUtil.createTileCache(
            mapView.context, cacheId, mapView.model.displayModel.tileSize,
            1f, TILE_CACHE_OVERDRAW, persistent
        )
        if (darkModeEnabled) {
            tileCache = DarkModeTileCache(tileCache)
        }
    }

    private fun setupOnlineMap(chosenTileLayer: String) {
        val tileSource = when (chosenTileLayer) {
            "osm.humanitarian" -> HumanitarianTileSource.INSTANCE
            "osm.mapnik" -> MapnikTileSource.INSTANCE
            else -> MapnikTileSource.INSTANCE
        }
        tileSource.userAgent = "mapsforge-android"
        val downloadLayer = TileDownloadLayer(
            tileCache,
            mapView.model.mapViewPosition,
            tileSource,
            AndroidGraphicFactory.INSTANCE
        )
        sync {
            mapView.layerManager.layers.add(0, downloadLayer)
            mapView.setZoomLevelMin(tileSource.zoomLevelMin)
            mapView.setZoomLevelMax(tileSource.zoomLevelMax)
            downloadLayer.start()
        }
    }

    private fun setupOfflineMap() {
        val multiMapDataStore = MultiMapDataStore(MultiMapDataStore.DataPolicy.RETURN_ALL)
        var theme: XmlRenderTheme? = null
        var loadedMaps = 0

        // 设置里的“详细离线地图”开关打开时，优先使用内置详细主题；
        // 关闭时不加载它，完全沿用原来的默认主题/外部主题逻辑。
        if (userPreferences.detailedOfflineMap) {
            theme = loadBundledDetailedTheme()
        }

        // 1. 优先读取通过“导入离线地图文件”保存在应用内部目录的地图。
        //    这种方式不依赖外部存储卡挂载，也不依赖文件夹授权。
        val internalDir = File(activity.filesDir, "offline_maps")
        val internalMaps = internalDir.listFiles { file ->
            file.isFile && file.name.endsWith(".map", ignoreCase = true) && file.length() > 0
        } ?: emptyArray()
        Log.i(TAG, "内部离线地图目录: ${internalDir.absolutePath}, 文件数: ${internalMaps.size}")
        for (file in internalMaps) {
            try {
                Log.i(TAG, "读取内部离线地图: ${file.name}, 大小=${file.length()}")
                val mapFile = MapFile(file)
                rememberOfflineZoomMax(mapFile)
                multiMapDataStore.addMapDataStore(mapFile, true, true)
                loadedMaps++
            } catch (e: Exception) {
                Log.e(TAG, "内部离线地图读取失败: ${file.name}", e)
                showMapError("离线地图读取失败：${file.name}（${e.message ?: e.javaClass.simpleName}）")
            }
        }

        // 2. 没有导入过地图时，再使用设置里选择的离线地图目录（Android 文件选择器授权）。
        if (loadedMaps == 0) {
            val documentFile = findMapDirectory()
            if (documentFile != null) {
                val files = documentFile.listFiles()
                Log.i(TAG, "离线地图目录: ${documentFile.uri}, 文件数: ${files.size}")
                Log.i(TAG, "目录内文件: " + files.joinToString { "${it.name}(isFile=${it.isFile}, canRead=${it.canRead()}, size=${it.length()})" })
                for (file in files) {
                    // Go through all files in the map directory
                    if (isRelevantFile(file)) {
                        val filename = file.name!!
                        try {
                            if (filename.endsWith(".map", ignoreCase = true)) {
                                Log.i(TAG, "读取离线地图: $filename, 大小=${file.length()}")
                                loadMapFileTo(file, multiMapDataStore)
                                loadedMaps++
                            } else if (filename.endsWith(".zip", ignoreCase = true)) {
                                if (theme == null) {
                                    theme = loadRenderThemeZip(file)
                                }
                            } else {
                                if (theme == null) {
                                    theme = loadRenderThemeXml(file)
                                }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "离线地图文件处理失败: $filename", e)
                            showMapError("离线地图读取失败：${filename}（${e.message ?: e.javaClass.simpleName}）")
                        }
                    }
                }
            }
        }
        if (loadedMaps == 0) {
            Log.e(TAG, "没有找到可读取的 .map 离线地图文件")
            showMapError("离线地图加载失败：目录里没有可读取的 .map 文件")
        }
        if (theme == null) {
            theme = InternalRenderTheme.DEFAULT
        }

        // 限制离线地图的最大缩放层级：默认按地图包自身支持的最大层级，避免无意义地一直放大
        val zoomMaxLimit: Byte = when {
            OFFLINE_ZOOM_MAX_FIXED > 0 -> OFFLINE_ZOOM_MAX_FIXED.toByte()
            offlineZoomMaxFromData > 0 -> offlineZoomMaxFromData
            loadedMaps > 0 -> OFFLINE_ZOOM_FALLBACK_MAX.toByte()
            else -> 0
        }
        if (zoomMaxLimit > 0) {
            Log.i(TAG, "离线地图缩放上限: $zoomMaxLimit")
            sync { mapView.setZoomLevelMax(zoomMaxLimit) }
        }

        val renderLayer = TileRendererLayer(
            tileCache,
            multiMapDataStore,
            mapView.model.mapViewPosition,
            AndroidGraphicFactory.INSTANCE
        )
        renderLayer.setXmlRenderTheme(theme)
        // 离线地图路名字体大小跟随设置里的滑块（只影响离线矢量地图标注，不影响在线瓦片地图）
        val textScale = userPreferences.mapTextScale
            .coerceIn(OFFLINE_TEXT_SCALE_MIN, OFFLINE_TEXT_SCALE_MAX)
        renderLayer.setTextScale(textScale)

        sync {
            mapView.layerManager.layers.add(0, renderLayer)
        }
    }

    private fun loadBundledDetailedTheme(): XmlRenderTheme? {
        return try {
            val resourceProvider = ZipXmlThemeResourceProvider(
                ZipInputStream(BufferedInputStream(activity.assets.open(BUNDLED_DETAILED_THEME_ASSET)))
            )
            val xmlThemes = resourceProvider.xmlThemes
            Log.i(TAG, "内置详细离线主题包 XML: $xmlThemes")
            // Elevate.zip 里同时带 Elements.xml 和 Elevate.xml，这里明确选 Elevate.xml
            val selectedTheme = xmlThemes.firstOrNull {
                it.equals("Elevate.xml", ignoreCase = true) ||
                        it.endsWith("/Elevate.xml", ignoreCase = true)
            } ?: xmlThemes.firstOrNull {
                !it.equals("Elements.xml", ignoreCase = true) &&
                        !it.endsWith("/Elements.xml", ignoreCase = true)
            }
            if (selectedTheme != null) {
                Log.i(TAG, "启用内置详细离线地图样式: $selectedTheme")
                val zipTheme = ZipRenderTheme(selectedTheme, resourceProvider)
                // Elevate 有 stylemenu：不传回调会让所有禁用图层也一起画出来。
                // 这里按主题的默认样式（elv-hiking）选择对应分类，并打开它默认启用的叠加层。
                zipTheme.setMenuCallback(XmlRenderThemeMenuCallback { menuStyle ->
                    val baseLayer = menuStyle.getLayer(menuStyle.defaultValue)
                    if (baseLayer == null) {
                        Log.w(TAG, "详细主题缺少默认样式: ${menuStyle.defaultValue}")
                        null
                    } else {
                        val categories = baseLayer.categories.toMutableSet()
                        for (overlay in baseLayer.overlays) {
                            if (overlay.isEnabled) {
                                categories.addAll(overlay.categories)
                            }
                        }
                        Log.i(TAG, "详细主题样式: ${menuStyle.defaultValue}, 分类数=${categories.size}")
                        categories
                    }
                })
                zipTheme
            } else {
                Log.e(TAG, "内置详细主题包里没有找到可用主题")
                showMapError("详细离线地图主题加载失败，已回退默认地图样式")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "内置详细离线地图主题加载失败", e)
            showMapError("详细离线地图主题加载失败，已回退默认地图样式")
            null
        }
    }

    private fun loadRenderThemeXml(file: DocumentFile): XmlRenderTheme {
        return ContentRenderTheme(contentResolver, file.uri)
    }

    private fun loadRenderThemeZip(file: DocumentFile): XmlRenderTheme? {
        val xmlThemes = ZipXmlThemeResourceProvider.scanXmlThemes(
            ZipInputStream(
                BufferedInputStream(contentResolver.openInputStream(file.uri))
            )
        )
        // For the first zip file: load first theme of its content as XmlRenderTheme
        return if (xmlThemes.isNotEmpty()) {
            ZipRenderTheme(
                xmlThemes[0],
                ZipXmlThemeResourceProvider(
                    ZipInputStream(
                        BufferedInputStream(
                            contentResolver.openInputStream(file.uri)
                        )
                    )
                )
            )
        } else {
            null
        }
    }

    private fun loadMapFileTo(file: DocumentFile, dataStore: MultiMapDataStore) {
        // Android 11+ 通过文件选择器拿到的是 content:// 流，不同系统返回的流实现不一样。
        // 先复制到应用缓存目录，再用普通文件方式交给 Mapsforge 读取，兼容性更稳。
        val fileName = (file.name ?: "map.map").replace('/', '_')
        val cacheDir = File(activity.cacheDir, "offline_maps").apply { mkdirs() }
        val cachedFile = File(cacheDir, fileName)
        val sourceLength = file.length()
        val cacheValid = cachedFile.isFile && cachedFile.length() > 0 &&
                (sourceLength <= 0 || cachedFile.length() == sourceLength)
        if (!cacheValid) {
            Log.i(TAG, "复制离线地图到缓存: $fileName ($sourceLength 字节)")
            val tempFile = File(cacheDir, "$fileName.tmp")
            val input = contentResolver.openInputStream(file.uri)
                ?: throw IOException("打不开文件")
            input.use { source ->
                tempFile.outputStream().use { target ->
                    source.copyTo(target)
                }
            }
            if (!tempFile.renameTo(cachedFile)) {
                tempFile.copyTo(cachedFile, overwrite = true)
                tempFile.delete()
            }
        }
        Log.i(TAG, "离线地图缓存文件: ${cachedFile.absolutePath}, 大小=${cachedFile.length()}")
        val mapFile = MapFile(cachedFile)
        rememberOfflineZoomMax(mapFile)
        dataStore.addMapDataStore(mapFile, true, true)
    }

    private fun showMapError(message: String) {
        activity.runOnUiThread {
            Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun isRelevantFile(file: DocumentFile): Boolean {
        // 注意：不要用 DocumentFile.canRead() 过滤。
        // 部分系统（ColorOS/Android 11+）对文件选择器授权的文件会错误返回 false，
        // 导致明明存在的 .map 被直接跳过。这里只按文件名筛选，真正读取失败会在后面捕获并提示。
        val filename = file.name ?: return false
        return filename.endsWith(".map", ignoreCase = true) ||
                filename.endsWith(".xml", ignoreCase = true) ||
                filename.endsWith(".zip", ignoreCase = true)
    }

    private fun findMapDirectory(): DocumentFile? {
        val directoryPath = userPreferences.offlineMapDirectoryName ?: return null
        val mapDirectoryUri = Uri.parse(directoryPath)
        return DocumentFile.fromTreeUri(activity, mapDirectoryUri)
    }

    private fun sync(action: () -> Unit) {
        activity.runOnUiThread(action)
    }

    companion object {
        private const val TAG = "FitoTrackMapManager"
        private const val BUNDLED_DETAILED_THEME_ASSET = "mapsforge/Elevate.zip"
        // 离线地图最大缩放层级：0 表示自动按离线地图包自身的最大层级限制；
        // 想固定层级就把这里改成 15～22 之间的整数（例如 17）
        private const val OFFLINE_ZOOM_MAX_FIXED = 0
        // 地图包里读不到层级信息时的兜底上限
        private const val OFFLINE_ZOOM_FALLBACK_MAX = 18
        // 瓦片缓存的 overdraw 余量（mapsforge 的 double 参数）：越大缓存瓦片越多，
        // 越不容易在放大或拖动时丢瓦片，内存占用也越大。默认 1.2，这里 1.8 约多一倍瓦片。
        private const val TILE_CACHE_OVERDRAW = 1.8
        private const val OFFLINE_TEXT_SCALE_MIN = 0.8f
        private const val OFFLINE_TEXT_SCALE_MAX = 2.5f
        private val DARK_MODE_BACKGROUND_COLOR = 0xFF121212.toInt()

        @JvmStatic
        fun initMapProvider(activity: Activity) {
            // This sets the device scale factor so the map is displayed accordingly
            AndroidGraphicFactory.createInstance(activity.application)
            initSvgCache(activity)
            DisplayModel.setDefaultUserScaleFactor(0.85f)
        }

        private fun initSvgCache(activity: Activity) {
            val svgCache = File(activity.cacheDir, "svg")
            if (!svgCache.exists()) svgCache.mkdir()
            AndroidGraphicFactory.INSTANCE.setSvgCacheDir(svgCache)
        }
    }
}