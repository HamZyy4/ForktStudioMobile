package com.forkt.studio.ui.panels

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.zIndex
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forkt.studio.data.model.RobloxInstance
import com.forkt.studio.data.model.RobloxPropertyValue
import com.forkt.studio.ui.StudioTab
import com.forkt.studio.ui.StudioViewModel
import com.forkt.studio.ui.theme.ForktColors
import com.forkt.studio.ui.theme.JetBrainsMonoFamily
import kotlin.math.cos
import kotlin.math.sin

private data class ViewportBox(
    val instance: RobloxInstance,
    val cx: Float,
    val cy: Float,
    val cz: Float,
    val sx: Float,
    val sy: Float,
    val sz: Float,
    val r00: Float, val r01: Float, val r02: Float,
    val r10: Float, val r11: Float, val r12: Float,
    val r20: Float, val r21: Float, val r22: Float,
    val color: Color,
    val alpha: Float
)

private data class ProjectedFace(
    val uid: String,
    val pts: List<Offset>,
    val avgDepth: Float,
    val fill: Color,
    val isSelected: Boolean
)

@Composable
fun Viewport3DPanel(
    vm: StudioViewModel,
    modifier: Modifier = Modifier
) {
    var yaw by remember { mutableFloatStateOf(0.65f) }
    var pitch by remember { mutableFloatStateOf(0.45f) }
    var zoom by remember { mutableFloatStateOf(6.5f) }
    val smooth = spring<Float>(stiffness = Spring.StiffnessMediumLow)
    val yawAnim = animateFloatAsState(yaw, smooth, label = "yaw")
    val pitchAnim = animateFloatAsState(pitch, smooth, label = "pitch")
    val zoomAnim = animateFloatAsState(zoom, smooth, label = "zoom")
    val camHold = remember { FloatArray(6) }
    var tx by remember { mutableFloatStateOf(0f) }
    var ty by remember { mutableFloatStateOf(0f) }
    var tz by remember { mutableFloatStateOf(0f) }
    val txA = animateFloatAsState(tx, smooth, label = "tx").value
    val tyA = animateFloatAsState(ty, smooth, label = "ty").value
    val tzA = animateFloatAsState(tz, smooth, label = "tz").value
    camHold[0] = yawAnim.value; camHold[1] = pitchAnim.value; camHold[2] = zoomAnim.value
    camHold[3] = txA; camHold[4] = tyA; camHold[5] = tzA
    var tool by remember { mutableIntStateOf(0) }
    var showWireframe by remember { mutableStateOf(false) }

    val boxes = remember(vm.project.rootInstances) {
        val collected = mutableListOf<ViewportBox>()
        fun walk(node: RobloxInstance) {
            val isPart = node.className in setOf(
                "Part", "SpawnLocation", "MeshPart", "WedgePart", "Seat", "TrussPart", "VehicleSeat"
            )
            if (isPart) {
                val cf = node.properties["CFrame"] as? RobloxPropertyValue.CFrameVal
                val pos = node.positionVec3
                val size = node.sizeVec3 ?: RobloxPropertyValue.Vector3Val(4f, 1f, 2f)
                val rgb = node.partColorRgb
                val color = if (rgb != null) {
                    Color(rgb.first.coerceIn(0f, 1f), rgb.second.coerceIn(0f, 1f), rgb.third.coerceIn(0f, 1f))
                } else Color(0.64f, 0.64f, 0.65f)

                collected.add(
                    ViewportBox(
                        instance = node,
                        cx = cf?.x ?: pos?.x ?: 0f,
                        cy = cf?.y ?: pos?.y ?: 0f,
                        cz = cf?.z ?: pos?.z ?: 0f,
                        sx = size.x.coerceAtLeast(0.2f),
                        sy = size.y.coerceAtLeast(0.2f),
                        sz = size.z.coerceAtLeast(0.2f),
                        r00 = cf?.r00 ?: 1f, r01 = cf?.r01 ?: 0f, r02 = cf?.r02 ?: 0f,
                        r10 = cf?.r10 ?: 0f, r11 = cf?.r11 ?: 1f, r12 = cf?.r12 ?: 0f,
                        r20 = cf?.r20 ?: 0f, r21 = cf?.r21 ?: 0f, r22 = cf?.r22 ?: 1f,
                        color = color,
                        alpha = (1f - node.transparency).coerceIn(0.15f, 1f)
                    )
                )
            }
            node.children.forEach { walk(it) }
        }
        vm.project.rootInstances.forEach { walk(it) }
        collected
    }

    // Keep latest projected faces for tap hit-testing
    // Plain holder (not Compose state): written during draw, read only from tap handler.
    val cheapStroke = boxes.size <= 1500
    val boxesNow by rememberUpdatedState(boxes)
    val faceHolder = remember { arrayOf<List<ProjectedFace>>(emptyList()) }
    val selected = vm.selectedInstance()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ForktColors.BgVoid)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Viewport Header Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("3D Studio Viewport", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "${boxes.size} parts rendered · Drag to orbit · Tap part to select",
                    color = ForktColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = showWireframe,
                    onClick = { showWireframe = !showWireframe },
                    label = { Text("Wire", fontSize = 11.sp) }
                )
                FilledTonalIconButton(
                    onClick = { yaw = 0.65f; pitch = 0.45f; zoom = 6.5f },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Default.CenterFocusStrong, contentDescription = "Reset Camera", modifier = Modifier.size(16.dp))
                }
            }
        }

        // Main 3D Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF0D131F))
                .border(1.dp, ForktColors.BorderSubtle, RoundedCornerShape(16.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val first = awaitFirstDown(requireUnconsumed = false)
                        var axis = -1
                        var snapped = false
                        val sb = boxesNow.firstOrNull { it.instance.uid == vm.selectedUid }
                        if (tool != 0 && sb != null) {
                            var best = 60f
                            for (i in 0..2) {
                                val d = axisDir(sb, i, tool == 2); val len = handleLen(sb)
                                val e = camProject(sb.cx + d[0] * len, sb.cy + d[1] * len, sb.cz + d[2] * len, camHold, size.width.toFloat(), size.height.toFloat())
                                val dist = (e - first.position).getDistance()
                                if (dist < best) { best = dist; axis = i }
                            }
                        }
                        do {
                            val ev = awaitPointerEvent()
                            val down = ev.changes.count { it.pressed }
                            val gb = if (axis >= 0) boxesNow.firstOrNull { it.instance.uid == vm.selectedUid } else null
                            if (axis >= 0 && gb != null && down == 1) {
                                val dl = ev.changes[0].positionChange()
                                val dir = axisDir(gb, axis, tool == 2)
                                val w = size.width.toFloat(); val h = size.height.toFloat()
                                val c0 = camProject(gb.cx, gb.cy, gb.cz, camHold, w, h)
                                val c1 = camProject(gb.cx + dir[0], gb.cy + dir[1], gb.cz + dir[2], camHold, w, h)
                                val sx = c1.x - c0.x; val sy = c1.y - c0.y
                                val l2 = (sx * sx + sy * sy).coerceAtLeast(1f)
                                var px = gb.cx; var py = gb.cy; var pz = gb.cz
                                var szx = gb.sx; var szy = gb.sy; var szz = gb.sz
                                var r = floatArrayOf(gb.r00, gb.r01, gb.r02, gb.r10, gb.r11, gb.r12, gb.r20, gb.r21, gb.r22)
                                val along = (dl.x * sx + dl.y * sy) / l2
                                when (tool) {
                                    1 -> { px += dir[0] * along; py += dir[1] * along; pz += dir[2] * along }
                                    2 -> { val g = along * 2f
                                        when (axis) { 0 -> szx = (szx + g).coerceAtLeast(0.2f); 1 -> szy = (szy + g).coerceAtLeast(0.2f); else -> szz = (szz + g).coerceAtLeast(0.2f) } }
                                    3 -> r = rotated(gb, axis, (dl.x * -sy + dl.y * sx) / kotlin.math.sqrt(l2) * 0.012f)
                                }
                                vm.transformPart(
                                    gb.instance.uid,
                                    RobloxPropertyValue.CFrameVal(px, py, pz, r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8]),
                                    RobloxPropertyValue.Vector3Val(szx, szy, szz), !snapped
                                )
                                snapped = true
                            } else if (down >= 2) {
                                val pan = ev.calculatePan()
                                val k = zoom * (minOf(size.width, size.height) / 420f)
                                tx += (cos(yaw) * pan.x) / k; tz -= (sin(yaw) * pan.x) / k
                                ty += pan.y / k
                                zoom = (zoom * ev.calculateZoom()).coerceIn(1f, 30f)
                            } else if (down == 1) {
                                val d = ev.changes[0].positionChange()
                                yaw -= d.x * 0.008f
                                pitch = (pitch + d.y * 0.008f).coerceIn(-1.35f, 1.35f)
                            }
                            ev.changes.forEach { if (it.positionChanged()) it.consume() }
                        } while (ev.changes.any { it.pressed })
                    }
                }
                .pointerInput(boxes) {
                    detectTapGestures(onDoubleTap = {
                        boxesNow.firstOrNull { it.instance.uid == vm.selectedUid }?.let { tx = it.cx; ty = it.cy; tz = it.cz; zoom = 9f }
                    }) { tap ->
                        val hit = faceHolder[0].asReversed().firstOrNull { face ->
                            pointInPolygon(tap, face.pts)
                        }
                        if (hit != null) {
                            vm.project.findByUid(hit.uid)?.let { vm.selectInstance(it) }
                        }
                    }
                }
        ) {
            Column(
                Modifier.align(Alignment.CenterStart).zIndex(2f).padding(6.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xCC0D1120)),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                listOf("↖" to 0, "✥" to 1, "⤢" to 2, "⟳" to 3).forEach { (glyph, id) ->
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (tool == id) Color(0xFF2563EB) else Color.Transparent)
                            .clickable { tool = id },
                        contentAlignment = Alignment.Center
                    ) { Text(glyph, color = Color.White, fontSize = 20.sp) }
                }
            }
            val selBox = boxes.firstOrNull { it.instance.uid == vm.selectedUid }
            if (tool != 0 && selBox != null) Canvas(Modifier.fillMaxSize().zIndex(1f)) {
                val c0 = camProject(selBox.cx, selBox.cy, selBox.cz, camHold, size.width, size.height)
                for (i in 0..2) {
                    val d = axisDir(selBox, i, tool == 2); val len = handleLen(selBox)
                    val e = camProject(selBox.cx + d[0] * len, selBox.cy + d[1] * len, selBox.cz + d[2] * len, camHold, size.width, size.height)
                    val col = listOf(Color(0xFFEF4444), Color(0xFF22C55E), Color(0xFF3B82F6))[i]
                    drawLine(col, c0, e, 5f)
                    when (tool) {
                        2 -> drawRect(col, e - Offset(14f, 14f), androidx.compose.ui.geometry.Size(28f, 28f))
                        3 -> drawCircle(col, 18f, e, style = Stroke(5f))
                        else -> drawCircle(col, 16f, e)
                    }
                }
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val cxScreen = w / 2f
                val cyScreen = h / 2f
                val scale = zoomAnim.value * (minOf(w, h) / 420f)

                val cosY = cos(yawAnim.value); val sinY = sin(yawAnim.value)
                val cosP = cos(pitchAnim.value); val sinP = sin(pitchAnim.value)

                fun projectPoint(wx: Float, wy: Float, wz: Float): Triple<Float, Float, Float> {
                    val px = wx - txA; val py = wy - tyA; val pz = wz - tzA
                    // Rotate around Y (yaw)
                    val x1 = px * cosY - pz * sinY
                    val z1 = px * sinY + pz * cosY
                    // Rotate around X (pitch)
                    val y2 = py * cosP + z1 * sinP
                    val z2 = z1 * cosP - py * sinP
                    // Perspective factor
                    val camDist = 140f
                    val persp = camDist / (camDist + z2).coerceAtLeast(18f)
                    return Triple(
                        cxScreen - x1 * scale * persp,
                        cyScreen - y2 * scale * persp,
                        z2
                    )
                }

                // Draw ground grid (y = 0)
                val gridExtent = 60
                val gridStep = 10
                for (g in -gridExtent..gridExtent step gridStep) {
                    val a = projectPoint(g.toFloat(), 0f, -gridExtent.toFloat())
                    val b = projectPoint(g.toFloat(), 0f, gridExtent.toFloat())
                    drawLine(
                        color = if (g == 0) ForktColors.AccentBlue.copy(alpha = 0.45f) else Color(0xFF1E293B),
                        start = Offset(a.first, a.second),
                        end = Offset(b.first, b.second),
                        strokeWidth = if (g == 0) 2f else 1f
                    )
                    val c = projectPoint(-gridExtent.toFloat(), 0f, g.toFloat())
                    val d = projectPoint(gridExtent.toFloat(), 0f, g.toFloat())
                    drawLine(
                        color = if (g == 0) ForktColors.AccentRose.copy(alpha = 0.45f) else Color(0xFF1E293B),
                        start = Offset(c.first, c.second),
                        end = Offset(d.first, d.second),
                        strokeWidth = if (g == 0) 2f else 1f
                    )
                }

                // Build faces for all boxes
                val faces = mutableListOf<ProjectedFace>()
                val faceIndices = arrayOf(
                    intArrayOf(0, 1, 2, 3) to 0.78f, // back
                    intArrayOf(4, 5, 6, 7) to 1.00f, // front
                    intArrayOf(0, 4, 7, 3) to 0.85f, // left
                    intArrayOf(1, 5, 6, 2) to 0.90f, // right
                    intArrayOf(3, 2, 6, 7) to 1.05f, // top
                    intArrayOf(0, 1, 5, 4) to 0.65f  // bottom
                )

                for (box in boxes) {
                    val mesh = com.forkt.studio.data.AssetRepo.meshes[meshKey(box.instance)]
                    if (mesh != null) {
                        for (t in mesh.indices step 9) {
                            val tri = (0..2).map { k ->
                                val x = mesh[t + k * 3] * box.sx
                                val y = mesh[t + k * 3 + 1] * box.sy
                                val z = mesh[t + k * 3 + 2] * box.sz
                                projectPoint(
                                    box.cx + box.r00 * x + box.r01 * y + box.r02 * z,
                                    box.cy + box.r10 * x + box.r11 * y + box.r12 * z,
                                    box.cz + box.r20 * x + box.r21 * y + box.r22 * z
                                )
                            }
                            val pts = tri.map { Offset(it.first, it.second) }
                            val ax = (mesh[t + 3] - mesh[t]) * box.sx; val ay = (mesh[t + 4] - mesh[t + 1]) * box.sy; val az = (mesh[t + 5] - mesh[t + 2]) * box.sz
                            val bx = (mesh[t + 6] - mesh[t]) * box.sx; val by = (mesh[t + 7] - mesh[t + 1]) * box.sy; val bz = (mesh[t + 8] - mesh[t + 2]) * box.sz
                            val nx = ay * bz - az * by; val ny = az * bx - ax * bz; val nz = ax * by - ay * bx
                            val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.0001f)
                            val light = 0.65f + 0.35f * kotlin.math.abs(box.r10 * nx + box.r11 * ny + box.r12 * nz) / len
                            faces.add(ProjectedFace(box.instance.uid, pts + pts[2], (tri[0].third + tri[1].third + tri[2].third) / 3f,
                                Color(box.color.red * light, box.color.green * light, box.color.blue * light, box.alpha),
                                box.instance.uid == vm.selectedUid))
                        }
                        continue
                    }
                    val hx = box.sx / 2f; val hy = box.sy / 2f; val hz = box.sz / 2f
                    val localVerts = arrayOf(
                        floatArrayOf(-hx, -hy, -hz),
                        floatArrayOf(hx, -hy, -hz),
                        floatArrayOf(hx, hy, -hz),
                        floatArrayOf(-hx, hy, -hz),
                        floatArrayOf(-hx, -hy, hz),
                        floatArrayOf(hx, -hy, hz),
                        floatArrayOf(hx, hy, hz),
                        floatArrayOf(-hx, hy, hz)
                    )
                    val projected = localVerts.map { lv ->
                        val wx = box.cx + box.r00 * lv[0] + box.r01 * lv[1] + box.r02 * lv[2]
                        val wy = box.cy + box.r10 * lv[0] + box.r11 * lv[1] + box.r12 * lv[2]
                        val wz = box.cz + box.r20 * lv[0] + box.r21 * lv[1] + box.r22 * lv[2]
                        projectPoint(wx, wy, wz)
                    }
                    val isSel = box.instance.uid == vm.selectedUid
                    for ((idxs, shade) in faceIndices) {
                        val pts = idxs.map { Offset(projected[it].first, projected[it].second) }
                        val depth = idxs.map { projected[it].third }.average().toFloat()
                        val shaded = Color(
                            red = (box.color.red * shade).coerceIn(0f, 1f),
                            green = (box.color.green * shade).coerceIn(0f, 1f),
                            blue = (box.color.blue * shade).coerceIn(0f, 1f),
                            alpha = box.alpha
                        )
                        faces.add(ProjectedFace(box.instance.uid, pts, depth, shaded, isSel))
                    }
                }

                // Painter's algorithm: far to near (larger z2 = farther)
                faces.sortByDescending { it.avgDepth }
                faceHolder[0] = faces

                for (face in faces) {
                    if (face.pts.all { it.x < -40f } || face.pts.all { it.x > w + 40f } ||
                        face.pts.all { it.y < -40f } || face.pts.all { it.y > h + 40f }) continue
                    val path = Path().apply {
                        moveTo(face.pts[0].x, face.pts[0].y)
                        lineTo(face.pts[1].x, face.pts[1].y)
                        lineTo(face.pts[2].x, face.pts[2].y)
                        lineTo(face.pts[3].x, face.pts[3].y)
                        close()
                    }
                    if (!showWireframe) {
                        drawPath(path, color = face.fill)
                    }
                    if (showWireframe || face.isSelected || (cheapStroke && face.pts[2] != face.pts[3])) drawPath(
                        path = path,
                        color = if (face.isSelected) ForktColors.AccentCyan else Color(0xFF0A0D14).copy(alpha = 0.5f),
                        style = Stroke(width = if (face.isSelected) 2.5f else 1f)
                    )
                }
            }

            // Zoom Controls Overlay
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = { zoom = (zoom * 1.25f).coerceAtMost(24f) },
                    containerColor = ForktColors.BgElevated,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In", modifier = Modifier.size(18.dp))
                }
                SmallFloatingActionButton(
                    onClick = { zoom = (zoom * 0.8f).coerceAtLeast(1.5f) },
                    containerColor = ForktColors.BgElevated,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out", modifier = Modifier.size(18.dp))
                }
            }

            // Quick Add Part button
            AssistChip(
                onClick = {
                    val workspaceUid = vm.project.rootInstances.firstOrNull { it.className == "Workspace" }?.uid
                        ?: vm.project.rootInstances.firstOrNull()?.uid
                    vm.addInstance("Part", workspaceUid)
                },
                label = { Text("+ Part", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Default.ViewInAr, null, modifier = Modifier.size(14.dp)) },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = ForktColors.BgElevated.copy(alpha = 0.92f),
                    labelColor = ForktColors.AccentCyan
                ),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            )
        }

        // Selected Part Transform Bar
        Card(
            colors = CardDefaults.cardColors(containerColor = ForktColors.BgCard),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (selected == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tap a 3D Part in the viewport or Explorer to move/inspect.", color = ForktColors.TextSecondary, fontSize = 12.sp)
                }
            } else {
                val pos = selected.positionVec3
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(selected.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                if (pos != null) "Pos: (%.1f, %.1f, %.1f)".format(pos.x, pos.y, pos.z)
                                else selected.className,
                                color = ForktColors.AccentCyan,
                                fontSize = 11.sp,
                                fontFamily = JetBrainsMonoFamily
                            )
                        }
                        TextButton(onClick = { vm.activeTab = StudioTab.PROPERTIES }) {
                            Text("Properties", fontSize = 12.sp)
                        }
                    }
                    if (pos != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            NudgeBtn("-X", Modifier.weight(1f)) { vm.nudgePartPosition(selected.uid, -1f, 0f, 0f) }
                            NudgeBtn("+X", Modifier.weight(1f)) { vm.nudgePartPosition(selected.uid, 1f, 0f, 0f) }
                            NudgeBtn("-Y", Modifier.weight(1f)) { vm.nudgePartPosition(selected.uid, 0f, -1f, 0f) }
                            NudgeBtn("+Y", Modifier.weight(1f)) { vm.nudgePartPosition(selected.uid, 0f, 1f, 0f) }
                            NudgeBtn("-Z", Modifier.weight(1f)) { vm.nudgePartPosition(selected.uid, 0f, 0f, -1f) }
                            NudgeBtn("+Z", Modifier.weight(1f)) { vm.nudgePartPosition(selected.uid, 0f, 0f, 1f) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NudgeBtn(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(34.dp),
        contentPadding = PaddingValues(0.dp),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = ForktColors.BgElevated,
            contentColor = ForktColors.TextPrimary
        )
    ) {
        Text(label, fontSize = 11.sp, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.SemiBold)
    }
}

private fun pointInPolygon(p: Offset, poly: List<Offset>): Boolean {
    var inside = false
    var j = poly.lastIndex
    for (i in poly.indices) {
        val xi = poly[i].x; val yi = poly[i].y
        val xj = poly[j].x; val yj = poly[j].y
        val intersect = ((yi > p.y) != (yj > p.y)) &&
            (p.x < (xj - xi) * (p.y - yi) / ((yj - yi).takeIf { it != 0f } ?: 0.0001f) + xi)
        if (intersect) inside = !inside
        j = i
    }
    return inside
}

private fun camProject(wx: Float, wy: Float, wz: Float, c: FloatArray, w: Float, h: Float): Offset {
    val px = wx - c[3]; val py = wy - c[4]; val pz = wz - c[5]
    val x1 = px * cos(c[0]) - pz * sin(c[0]); val z1 = px * sin(c[0]) + pz * cos(c[0])
    val y2 = py * cos(c[1]) + z1 * sin(c[1]); val z2 = z1 * cos(c[1]) - py * sin(c[1])
    val persp = 140f / (140f + z2).coerceAtLeast(18f)
    val scale = c[2] * (minOf(w, h) / 420f)
    return Offset(w / 2f - x1 * scale * persp, h / 2f - y2 * scale * persp)
}

private fun axisDir(b: ViewportBox, i: Int, local: Boolean): FloatArray = when {
    !local -> FloatArray(3).also { it[i] = 1f }
    i == 0 -> floatArrayOf(b.r00, b.r10, b.r20)
    i == 1 -> floatArrayOf(b.r01, b.r11, b.r21)
    else -> floatArrayOf(b.r02, b.r12, b.r22)
}

private fun handleLen(b: ViewportBox) = maxOf(b.sx, b.sy, b.sz) / 2f + 2f

private fun rotated(b: ViewportBox, axis: Int, a: Float): FloatArray {
    val r = floatArrayOf(b.r00, b.r01, b.r02, b.r10, b.r11, b.r12, b.r20, b.r21, b.r22)
    val c = cos(a); val s = sin(a)
    val m = when (axis) {
        0 -> floatArrayOf(1f, 0f, 0f, 0f, c, -s, 0f, s, c)
        1 -> floatArrayOf(c, 0f, s, 0f, 1f, 0f, -s, 0f, c)
        else -> floatArrayOf(c, -s, 0f, s, c, 0f, 0f, 0f, 1f)
    }
    return FloatArray(9) { k -> val i = k / 3; val j = k % 3; m[i * 3] * r[j] + m[i * 3 + 1] * r[3 + j] + m[i * 3 + 2] * r[6 + j] }
}
