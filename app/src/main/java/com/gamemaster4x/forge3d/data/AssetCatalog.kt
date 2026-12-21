package com.gamemaster4x.forge3d.data

import com.gamemaster4x.forge3d.ui.icons.ForgeIconType

enum class AssetCategory(val title: String) {
    SHAPES_3D("3D Shapes"),
    SHAPES_2D("2D Shapes"),
    LOW_POLY("Low-Poly Models")
}

data class ForgeAssetItem(
    val typeId: Int,
    val name: String,
    val category: AssetCategory,
    val icon: ForgeIconType,
    val subtitle: String
)

object AssetCatalog {
    val allAssets: List<ForgeAssetItem> = listOf(
        // 3D Shapes (0..7)
        ForgeAssetItem(0, "Cube", AssetCategory.SHAPES_3D, ForgeIconType.OBJECT_PROPS, "12 Tris"),
        ForgeAssetItem(1, "Sphere", AssetCategory.SHAPES_3D, ForgeIconType.SOLID, "UV Sphere"),
        ForgeAssetItem(2, "Cylinder", AssetCategory.SHAPES_3D, ForgeIconType.ASSET_CYLINDER, "24 Segs"),
        ForgeAssetItem(3, "Cone", AssetCategory.SHAPES_3D, ForgeIconType.ASSET_CONE, "Pointed"),
        ForgeAssetItem(4, "Plane", AssetCategory.SHAPES_3D, ForgeIconType.LAYERS, "Flat Quad"),
        ForgeAssetItem(5, "Torus", AssetCategory.SHAPES_3D, ForgeIconType.ASSET_CIRCLE, "Donut Ring"),
        ForgeAssetItem(6, "Pyramid", AssetCategory.SHAPES_3D, ForgeIconType.ASSET_PYRAMID, "4-Sided"),
        ForgeAssetItem(7, "Capsule", AssetCategory.SHAPES_3D, ForgeIconType.MATCAP, "Rounded"),

        // 2D Shapes (8..13)
        ForgeAssetItem(8, "Circle 2D", AssetCategory.SHAPES_2D, ForgeIconType.ASSET_CIRCLE, "Flat Disc"),
        ForgeAssetItem(9, "Triangle 2D", AssetCategory.SHAPES_2D, ForgeIconType.ASSET_TRIANGLE, "3-Corner"),
        ForgeAssetItem(10, "Ring 2D", AssetCategory.SHAPES_2D, ForgeIconType.WIREFRAME, "Hollow"),
        ForgeAssetItem(11, "Star 2D", AssetCategory.SHAPES_2D, ForgeIconType.ASSET_STAR, "5-Point"),
        ForgeAssetItem(12, "Arch 2D", AssetCategory.SHAPES_2D, ForgeIconType.SNAP_MAGNET, "Curved"),
        ForgeAssetItem(13, "Hexagon 2D", AssetCategory.SHAPES_2D, ForgeIconType.ASSET_HEXAGON, "6-Sided"),

        // Low-Poly Procedural Models (14..19)
        ForgeAssetItem(14, "Toy Car", AssetCategory.LOW_POLY, ForgeIconType.ASSET_CAR, "4 Wheels"),
        ForgeAssetItem(15, "Pine Tree", AssetCategory.LOW_POLY, ForgeIconType.ASSET_TREE, "3 Tiers"),
        ForgeAssetItem(16, "Cozy House", AssetCategory.LOW_POLY, ForgeIconType.ASSET_HOUSE, "Pitched Roof"),
        ForgeAssetItem(17, "Rocket", AssetCategory.LOW_POLY, ForgeIconType.ASSET_ROCKET, "3 Fins"),
        ForgeAssetItem(18, "Chair", AssetCategory.LOW_POLY, ForgeIconType.ASSET_CHAIR, "Furniture"),
        ForgeAssetItem(19, "Low-Poly Human", AssetCategory.LOW_POLY, ForgeIconType.ASSET_HUMAN, "Base Mesh")
    )

    fun byCategory(category: AssetCategory): List<ForgeAssetItem> =
        allAssets.filter { it.category == category }
}
