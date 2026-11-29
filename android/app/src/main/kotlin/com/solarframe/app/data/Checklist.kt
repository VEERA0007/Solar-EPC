package com.solarframe.app.data

class CheckItem(val id: String, val text: String)

class CheckGroup(val title: String, val hint: String, val items: List<CheckItem>)

/** The installer's survey and inspection steps, from the first site visit to hand-over. */
val CHECKLIST = listOf(
    CheckGroup(
        "1  Site survey", "On the roof, with the drawing in hand.",
        listOf(
            CheckItem("s_loc", "Site location confirmed (live GPS or typed coordinates)"),
            CheckItem("s_out", "Roof outline measured on site and matched to the drawing"),
            CheckItem("s_lvl", "Parapet height, roof levels and slopes recorded"),
            CheckItem("s_obs", "Tanks, lift rooms, vents, AC units and other obstacles marked with heights"),
            CheckItem("s_nbr", "Neighbouring buildings, trees and poles that can shade the roof noted"),
            CheckItem("s_vid", "360° video and photos of every roof area taken"),
            CheckItem("s_str", "Roof type and strength checked; fixing method decided"),
            CheckItem("s_shd", "Shade looked at on site around 9 am and 3 pm"),
        ),
    ),
    CheckGroup(
        "2  Design review", "Before anything is ordered.",
        listOf(
            CheckItem("d_str", "Structure design passes (wind, members, frame)"),
            CheckItem("d_shd", "Shading analysis run and the loss accepted"),
            CheckItem("d_walk", "Walkways and maintenance access are clear to every module"),
            CheckItem("d_cad", "Plan sent to the designer as DXF and checked in AutoCAD"),
            CheckItem("d_pvs", "Scene imported into PVsyst and its shading checked"),
            CheckItem("d_ele", "Earthing, lightning arrestor and cable routes planned"),
        ),
    ),
    CheckGroup(
        "3  Installation inspection", "After the structure and modules are up.",
        listOf(
            CheckItem("i_anc", "Columns and anchors fixed as designed, correct bolts and grouting"),
            CheckItem("i_mem", "Members match the designed sections; bolts tight, welds and galvanising sound"),
            CheckItem("i_til", "Module tilt and row spacing as designed"),
            CheckItem("i_walk", "Walkways and edge protection in place"),
            CheckItem("i_mod", "Modules undamaged, clamps and torque correct"),
            CheckItem("i_cab", "DC and AC cabling and earthing tested"),
            CheckItem("i_asb", "As-built dimensions recorded and photos taken"),
        ),
    ),
)

val ALL_CHECK_IDS: List<String> = CHECKLIST.flatMap { g -> g.items.map { it.id } }
