package com.gamemaster4x.forge3d.data

import com.gamemaster4x.forge3d.ui.icons.ForgeIconType

enum class AssetCategory(val title: String) {
    SCENE("Scene"),
    SHAPES_3D("3D Shapes"),
    SHAPES_2D("2D Shapes"),
    LOW_POLY("Pro Models")
}

data class ForgeAssetItem(
    val typeId: Int,
    val name: String,
    val category: AssetCategory,
    val icon: ForgeIconType,
    val subtitle: String
)

object AssetCatalog {
    // Featured right at the top of "+ Add" Library for instant 1-tap Camera & Light placement
    val sceneEssentials: List<ForgeAssetItem> = listOf(
        ForgeAssetItem(20, "Camera", AssetCategory.SCENE, ForgeIconType.SCENE_CAMERA, "3D Viewpoint"),
        ForgeAssetItem(21, "Light", AssetCategory.SCENE, ForgeIconType.SCENE_LIGHT, "Point / Sun / Spot"),
        ForgeAssetItem(22, "Graph Sheet", AssetCategory.SCENE, ForgeIconType.GRAPH_SHEET, "2D Trace Grid")
    )

    val allAssets: List<ForgeAssetItem> = listOf(
        // 3D Shapes (0..7)
        ForgeAssetItem(0, "Cube", AssetCategory.SHAPES_3D, ForgeIconType.OBJECT_PROPS, "12 Tris"),
        ForgeAssetItem(1, "Sphere", AssetCategory.SHAPES_3D, ForgeIconType.SOLID, "UV Sphere"),
        ForgeAssetItem(2, "Cylinder", AssetCategory.SHAPES_3D, ForgeIconType.ASSET_CYLINDER, "24 Segs"),
        ForgeAssetItem(3, "Cone", AssetCategory.SHAPES_3D, ForgeIconType.ASSET_CONE, "Pointed"),
        ForgeAssetItem(4, "Plane", AssetCategory.SHAPES_3D, ForgeIconType.LAYERS, "0.02m Slab"),
        ForgeAssetItem(5, "Torus", AssetCategory.SHAPES_3D, ForgeIconType.ASSET_CIRCLE, "Donut Ring"),
        ForgeAssetItem(6, "Pyramid", AssetCategory.SHAPES_3D, ForgeIconType.ASSET_PYRAMID, "4-Sided"),
        ForgeAssetItem(7, "Capsule", AssetCategory.SHAPES_3D, ForgeIconType.MATCAP, "Rounded"),

        // 2D Shapes (8..13)
        ForgeAssetItem(8, "Circle 2D", AssetCategory.SHAPES_2D, ForgeIconType.ASSET_CIRCLE, "Thin Disc"),
        ForgeAssetItem(9, "Triangle 2D", AssetCategory.SHAPES_2D, ForgeIconType.ASSET_TRIANGLE, "3-Corner"),
        ForgeAssetItem(10, "Ring 2D", AssetCategory.SHAPES_2D, ForgeIconType.WIREFRAME, "Hollow"),
        ForgeAssetItem(11, "Star 2D", AssetCategory.SHAPES_2D, ForgeIconType.ASSET_STAR, "5-Point"),
        ForgeAssetItem(12, "Arch 2D", AssetCategory.SHAPES_2D, ForgeIconType.SNAP_MAGNET, "Curved"),
        ForgeAssetItem(13, "Hexagon 2D", AssetCategory.SHAPES_2D, ForgeIconType.ASSET_HEXAGON, "6-Sided"),

        // Pro Articulated & Stylized Models (14..19)
        ForgeAssetItem(19, "Humanoid Robot", AssetCategory.LOW_POLY, ForgeIconType.ASSET_HUMAN, "5-Finger Body"),
        ForgeAssetItem(14, "Sports Car", AssetCategory.LOW_POLY, ForgeIconType.ASSET_CAR, "Aerodynamic"),
        ForgeAssetItem(16, "Suburban House", AssetCategory.LOW_POLY, ForgeIconType.ASSET_HOUSE, "Porch & Roof"),
        ForgeAssetItem(17, "Rocket", AssetCategory.LOW_POLY, ForgeIconType.ASSET_ROCKET, "3 Fins"),
        ForgeAssetItem(15, "Pine Tree", AssetCategory.LOW_POLY, ForgeIconType.ASSET_TREE, "3 Tiers"),
        ForgeAssetItem(18, "Chair", AssetCategory.LOW_POLY, ForgeIconType.ASSET_CHAIR, "Furniture")
    )

    fun byCategory(category: AssetCategory): List<ForgeAssetItem> =
        if (category == AssetCategory.SCENE) sceneEssentials
        else allAssets.filter { it.category == category }
}
