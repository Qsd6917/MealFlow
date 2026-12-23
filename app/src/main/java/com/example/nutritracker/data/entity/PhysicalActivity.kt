package com.example.nutritracker.data.entity

/**
 * Physical activity catalog based on the 2024 Adult Compendium of Physical Activities (Herrmann et al., 2024).
 */
data class PhysicalActivity(
    val code: String,
    val name: String,
    val description: String,
    val mets: Double,
    val category: ActivityCategory,
    val nameEn: String = name,
    val descriptionEn: String = description
) {
    fun displayName(isZh: Boolean): String = if (isZh) name else nameEn
    fun displayDescription(isZh: Boolean): String = if (isZh) description else descriptionEn
}

enum class ActivityCategory(val displayName: String, val displayNameEn: String) {
    RUNNING("跑步", "Running"),
    WALKING("步行与户外", "Walking & Outdoor"),
    BICYCLING("骑行", "Cycling"),
    CONDITIONING("健身与训练", "Conditioning"),
    WATER("水上运动", "Water Sports"),
    SPORT("球类与竞技", "Sports"),
    DANCE("舞蹈与操课", "Dance & Aerobics"),
    OTHER("冰雪与休闲", "Winter & Leisure");

    fun label(isZh: Boolean): String = if (isZh) displayName else displayNameEn
}

/**
 * Built-in physical activity database aligned with common Mi Fitness / Xiaomi Band modes
 * using MET values from the 2024 Adult Compendium of Physical Activities (Herrmann et al., 2024).
 */
object PhysicalActivityDatabase {

    private val allActivities: List<PhysicalActivity> = listOf(
        // Running (跑步) - add Mi Fitness modes
        PhysicalActivity("12020", "慢跑", "一般配速", 7.0, ActivityCategory.RUNNING, "Jogging", "General"),
        PhysicalActivity("12150", "户外跑步", "一般（约 8–9 km/h）", 8.3, ActivityCategory.RUNNING, "Outdoor Running", "General (~8–9 km/h)"),
        PhysicalActivity("12180", "室内跑步 / 跑步机", "一般", 8.0, ActivityCategory.RUNNING, "Indoor Running / Treadmill", "General"),
        PhysicalActivity("12060", "跑步（快跑）", "约 10 km/h", 9.8, ActivityCategory.RUNNING, "Running (Fast)", "~10 km/h"),
        PhysicalActivity("12100", "跑步（高速）", "约 12 km/h", 11.8, ActivityCategory.RUNNING, "Running (High Pace)", "~12 km/h"),
        PhysicalActivity("12140", "越野跑", "山地/越野路线", 9.0, ActivityCategory.RUNNING, "Trail Running", "Cross-country / trail"),
        PhysicalActivity("12160", "操场跑圈 / 间歇跑", "变速跑训练", 9.5, ActivityCategory.RUNNING, "Track / Interval Running", "Interval training"),
        PhysicalActivity("12029", "原地跑", "室内原地", 7.0, ActivityCategory.RUNNING, "Running in Place", "Indoor"),
        PhysicalActivity("12010", "跑走结合", "新手有氧燃脂", 6.0, ActivityCategory.RUNNING, "Run / Walk Intervals", "Beginner cardio"),
        PhysicalActivity("12170", "法特莱克跑", "变速耐力跑", 9.8, ActivityCategory.RUNNING, "Fartlek Running", "Speed play"),
        PhysicalActivity("12190", "长跑 / 马拉松训练", "耐力长距离", 10.5, ActivityCategory.RUNNING, "Long Run / Marathon", "Endurance distance"),
        PhysicalActivity("12035", "短跑 / 冲刺", "高强度间歇", 12.8, ActivityCategory.RUNNING, "Sprinting", "High intensity"),

        // Walking & Outdoor (步行与户外)
        PhysicalActivity("17160", "步行 / 健走", "休闲/中等速度", 3.5, ActivityCategory.WALKING, "Walking", "Leisure / moderate"),
        PhysicalActivity("17200", "户外健走（快走）", "约 5.5–6.5 km/h", 4.3, ActivityCategory.WALKING, "Brisk Walking", "~5.5–6.5 km/h"),
        PhysicalActivity("17190", "室内步行", "慢至中等速度", 3.0, ActivityCategory.WALKING, "Indoor Walking", "Slow to moderate"),
        PhysicalActivity("17195", "散步 / 饭后走", "轻松速度", 2.5, ActivityCategory.WALKING, "Casual Stroll", "Easy pace"),
        PhysicalActivity("17165", "遛狗", "一般", 3.0, ActivityCategory.WALKING, "Walking the Dog", "General"),
        PhysicalActivity("17170", "北欧健走", "持杖健走", 4.8, ActivityCategory.WALKING, "Nordic Walking", "General"),
        PhysicalActivity("17080", "徒步", "越野/郊野", 6.0, ActivityCategory.WALKING, "Hiking", "Cross-country"),
        PhysicalActivity("17010", "登山 / 背包徒步", "负重攀登", 7.0, ActivityCategory.WALKING, "Mountaineering / Backpacking", "General"),
        PhysicalActivity("17133", "爬楼梯", "慢至中等速度", 4.5, ActivityCategory.WALKING, "Stair Climbing", "Slow to moderate"),
        PhysicalActivity("17134", "爬楼梯（快速）", "高强度上楼", 8.8, ActivityCategory.WALKING, "Stair Climbing (Fast)", "Vigorous"),
        PhysicalActivity("15135", "攀岩（室内/抱石）", "中等至高强度", 7.5, ActivityCategory.WALKING, "Rock Climbing / Bouldering", "Moderate to vigorous"),
        PhysicalActivity("15136", "户外攀岩", "自然岩壁", 8.0, ActivityCategory.WALKING, "Outdoor Rock Climbing", "Natural rock"),
        PhysicalActivity("17031", "定向越野", "户外寻点", 9.0, ActivityCategory.WALKING, "Orienteering", "Outdoor"),
        PhysicalActivity("17250", "竞走", "快步竞技", 6.5, ActivityCategory.WALKING, "Race Walking", "Competitive"),
        PhysicalActivity("17082", "溯溪 / 涉水徒步", "户外探险", 6.5, ActivityCategory.WALKING, "River Trekking", "Outdoor adventure"),
        PhysicalActivity("17085", "攀冰", "高强度冰雪攀登", 8.0, ActivityCategory.WALKING, "Ice Climbing", "Vigorous"),
        PhysicalActivity("15510", "跑酷", "障碍跨越训练", 8.0, ActivityCategory.WALKING, "Parkour", "Obstacle training"),
        PhysicalActivity("17070", "狩猎 / 野外探索", "一般行走", 4.5, ActivityCategory.WALKING, "Trail Exploring", "General"),
        PhysicalActivity("17220", "推行婴儿车步行", "户外轻度", 4.0, ActivityCategory.WALKING, "Walking with Stroller", "Moderate"),

        // Cycling (骑行)
        PhysicalActivity("01015", "户外骑行", "一般通勤/休闲", 7.5, ActivityCategory.BICYCLING, "Outdoor Cycling", "General"),
        PhysicalActivity("01020", "轻松骑行", "休闲慢骑（<16 km/h）", 4.0, ActivityCategory.BICYCLING, "Leisure Cycling", "<16 km/h"),
        PhysicalActivity("01040", "公路骑行", "较快速度（20–25 km/h）", 10.0, ActivityCategory.BICYCLING, "Road Cycling", "20–25 km/h"),
        PhysicalActivity("01050", "公路竞速骑行", "高速骑行（>25 km/h）", 12.0, ActivityCategory.BICYCLING, "Fast Road Cycling", ">25 km/h"),
        PhysicalActivity("01009", "山地自行车", "一般越野", 8.5, ActivityCategory.BICYCLING, "Mountain Biking", "General"),
        PhysicalActivity("02010", "室内单车 / 动感单车", "中等至高强度", 7.5, ActivityCategory.BICYCLING, "Indoor Cycling / Spinning", "Moderate-vigorous"),
        PhysicalActivity("02012", "室内健身车（轻度）", "休闲蹬车", 4.8, ActivityCategory.BICYCLING, "Stationary Bike (Light)", "Light effort"),
        PhysicalActivity("01070", "小轮车 (BMX)", "一般", 8.5, ActivityCategory.BICYCLING, "BMX Cycling", "General"),
        PhysicalActivity("01080", "电助力骑行", "休闲通勤", 3.5, ActivityCategory.BICYCLING, "E-Bike Cycling", "Leisure / commute"),
        PhysicalActivity("01060", "骑行（爬坡）", "山地/坡道", 11.0, ActivityCategory.BICYCLING, "Hill Cycling", "Climbing"),
        PhysicalActivity("01090", "平衡车 / 滑步车", "轻度活动", 3.5, ActivityCategory.BICYCLING, "Balance Bike", "Light"),
        PhysicalActivity("01100", "独轮车", "平衡训练", 5.0, ActivityCategory.BICYCLING, "Unicycling", "General"),

        // Conditioning (健身与训练)
        PhysicalActivity("02040", "自由训练", "综合有氧/无氧", 5.5, ActivityCategory.CONDITIONING, "Freestyle Workout", "General mixed training"),
        PhysicalActivity("02030", "徒手健身", "轻到中等强度", 3.5, ActivityCategory.CONDITIONING, "Calisthenics", "Light-to-moderate effort"),
        PhysicalActivity("02020", "徒手健身（高强度）", "俯卧撑、仰卧起坐、引体向上", 7.5, ActivityCategory.CONDITIONING, "Calisthenics (Vigorous)", "Push-ups, sit-ups, pull-ups"),
        PhysicalActivity("02050", "力量训练", "哑铃、杠铃、器械", 6.0, ActivityCategory.CONDITIONING, "Strength Training", "Free weights or machines"),
        PhysicalActivity("02054", "器械训练", "健身房综合器械", 5.0, ActivityCategory.CONDITIONING, "Gym Machines", "Resistance machines"),
        PhysicalActivity("02055", "力量举 / 健美", "高强度抗阻训练", 6.0, ActivityCategory.CONDITIONING, "Powerlifting / Bodybuilding", "Vigorous resistance"),
        PhysicalActivity("02052", "核心训练", "平板支撑、卷腹、死虫式", 4.0, ActivityCategory.CONDITIONING, "Core Training", "Planks, crunches"),
        PhysicalActivity("02053", "腹肌训练", "卷腹、悬垂举腿", 4.5, ActivityCategory.CONDITIONING, "Ab Workout", "Crunches, leg raises"),
        PhysicalActivity("02056", "臀腿训练", "深蹲、硬拉、箭步蹲", 6.0, ActivityCategory.CONDITIONING, "Leg & Glute Workout", "Squats, deadlifts, lunges"),
        PhysicalActivity("02057", "上肢训练", "推举、划船、臂屈伸", 5.0, ActivityCategory.CONDITIONING, "Upper Body Workout", "Presses, rows, dips"),
        PhysicalActivity("02058", "背部训练", "引体向上、高位下拉", 5.5, ActivityCategory.CONDITIONING, "Back Workout", "Pull-ups, lat pulldowns"),
        PhysicalActivity("02059", "胸部训练", "卧推、飞鸟、俯卧撑", 5.5, ActivityCategory.CONDITIONING, "Chest Workout", "Bench press, flyes"),
        PhysicalActivity("02060", "弹力带训练", "一般抗阻", 3.5, ActivityCategory.CONDITIONING, "Resistance Band", "General"),
        PhysicalActivity("02062", "哑铃训练", "家用哑铃塑形", 5.0, ActivityCategory.CONDITIONING, "Dumbbell Workout", "General"),
        PhysicalActivity("02064", "杠铃训练", "综合力量", 6.0, ActivityCategory.CONDITIONING, "Barbell Workout", "General"),
        PhysicalActivity("02065", "壶铃训练", "摆荡/综合", 7.8, ActivityCategory.CONDITIONING, "Kettlebell", "General"),
        PhysicalActivity("02068", "跳绳", "一般/快速", 11.8, ActivityCategory.CONDITIONING, "Jump Rope", "Moderate-fast"),
        PhysicalActivity("02067", "跳绳（慢速）", "热身/休闲", 8.8, ActivityCategory.CONDITIONING, "Jump Rope (Slow)", "Warm-up / easy"),
        PhysicalActivity("02069", "开合跳", "间歇/有氧", 8.0, ActivityCategory.CONDITIONING, "Jumping Jacks", "Cardio"),
        PhysicalActivity("02070", "波比跳 / 登山者", "高强度全身", 9.5, ActivityCategory.CONDITIONING, "Burpees / Mountain Climbers", "Full body"),
        PhysicalActivity("02080", "划船机", "中等强度", 7.0, ActivityCategory.CONDITIONING, "Rowing Machine", "Moderate effort"),
        PhysicalActivity("02090", "椭圆机", "中等强度", 5.0, ActivityCategory.CONDITIONING, "Elliptical Trainer", "Moderate effort"),
        PhysicalActivity("02095", "踏步机 / 楼梯机", "一般", 9.0, ActivityCategory.CONDITIONING, "Stair Stepper", "General"),
        PhysicalActivity("02098", "滑雪机", "有氧耐力", 8.0, ActivityCategory.CONDITIONING, "SkiErg", "Cardio endurance"),
        PhysicalActivity("02101", "呼啦圈", "一般", 4.0, ActivityCategory.CONDITIONING, "Hula Hoop", "General"),
        PhysicalActivity("02112", "战绳训练", "高强度间歇", 10.3, ActivityCategory.CONDITIONING, "Battle Ropes", "Vigorous"),
        PhysicalActivity("02115", "悬吊训练 (TRX)", "自重核心", 5.5, ActivityCategory.CONDITIONING, "Suspension (TRX)", "General"),
        PhysicalActivity("02120", "水中健身", "水中有氧", 5.3, ActivityCategory.CONDITIONING, "Water Aerobics", "Aquatic fitness"),
        PhysicalActivity("02135", "CrossFit / 混合训练", "高强度循环", 9.0, ActivityCategory.CONDITIONING, "CrossFit / Circuit", "Vigorous circuit"),
        PhysicalActivity("02140", "Tabata 训练", "极限间歇", 10.5, ActivityCategory.CONDITIONING, "Tabata", "High intensity interval"),
        PhysicalActivity("02160", "瑜伽", "一般，哈他瑜伽", 3.0, ActivityCategory.CONDITIONING, "Yoga", "Hatha / general"),
        PhysicalActivity("02162", "流瑜伽 / 力量瑜伽", "较高强度", 4.0, ActivityCategory.CONDITIONING, "Vinyasa / Power Yoga", "Moderate-vigorous"),
        PhysicalActivity("02163", "空中瑜伽", "吊床柔韧训练", 3.8, ActivityCategory.CONDITIONING, "Aerial Yoga", "Hammock training"),
        PhysicalActivity("02165", "普拉提", "一般/垫上", 3.0, ActivityCategory.CONDITIONING, "Pilates", "General"),
        PhysicalActivity("02166", "核心床普拉提", "器械普拉提", 3.8, ActivityCategory.CONDITIONING, "Reformer Pilates", "Machine Pilates"),
        PhysicalActivity("02170", "拉伸 / 放松", "轻度柔韧训练", 2.3, ActivityCategory.CONDITIONING, "Stretching", "Mild flexibility work"),
        PhysicalActivity("02172", "热身 / 整理", "运动前后准备", 2.5, ActivityCategory.CONDITIONING, "Warm-up / Cool-down", "Light mobility"),
        PhysicalActivity("02175", "泡沫轴放松", "筋膜滚动恢复", 2.0, ActivityCategory.CONDITIONING, "Foam Rolling", "Recovery"),
        PhysicalActivity("02180", "呼吸训练 / 冥想", "正念放松", 1.3, ActivityCategory.CONDITIONING, "Breathing / Meditation", "Mindfulness"),
        PhysicalActivity("02210", "HIIT（中等强度）", "高强度间歇训练", 7.0, ActivityCategory.CONDITIONING, "HIIT (Moderate)", "Interval training"),
        PhysicalActivity("02214", "HIIT（高强度）", "波比跳、登山者、深蹲跳", 11.0, ActivityCategory.CONDITIONING, "HIIT (Vigorous)", "Burpees, climbers, jump squats"),
        PhysicalActivity("02035", "单杠 / 双杠", "自重支撑与拉升", 5.0, ActivityCategory.CONDITIONING, "Horizontal / Parallel Bars", "Bodyweight"),
        PhysicalActivity("02038", "健腹轮", "核心滚动", 4.8, ActivityCategory.CONDITIONING, "Ab Roller", "Core wheel"),
        PhysicalActivity("02042", "敏捷梯 / 协调训练", "脚步与灵敏度", 6.5, ActivityCategory.CONDITIONING, "Agility Ladder", "Footwork drills"),
        PhysicalActivity("15670", "太极拳 / 八段锦", "养生气功类", 3.0, ActivityCategory.CONDITIONING, "Tai Chi / Baduanjin", "Mind-body exercise"),
        PhysicalActivity("15672", "五禽戏 / 易筋经", "传统导引养生", 2.8, ActivityCategory.CONDITIONING, "Wuqinxi / Yijinjing", "Traditional qigong"),
        PhysicalActivity("02220", "俯卧撑 / 仰卧起坐", "专项自重", 4.5, ActivityCategory.CONDITIONING, "Push-ups / Sit-ups", "Bodyweight"),
        PhysicalActivity("02225", "深蹲训练", "自重/负重下肢", 5.0, ActivityCategory.CONDITIONING, "Squats", "Bodyweight / weighted"),
        PhysicalActivity("02230", "平衡训练", "波速球/单腿站立", 2.5, ActivityCategory.CONDITIONING, "Balance Training", "Stability"),

        // Water sports (水上运动)
        PhysicalActivity("18240", "游泳", "泳池，中等强度", 6.0, ActivityCategory.WATER, "Swimming", "Pool, moderate effort"),
        PhysicalActivity("18250", "公开水域游泳", "一般", 7.0, ActivityCategory.WATER, "Open Water Swimming", "General"),
        PhysicalActivity("18230", "自由泳", "中等速度", 8.3, ActivityCategory.WATER, "Freestyle", "Moderate pace"),
        PhysicalActivity("18260", "蛙泳", "休闲/中等速度", 5.3, ActivityCategory.WATER, "Breaststroke", "Moderate pace"),
        PhysicalActivity("18270", "仰泳", "一般", 4.8, ActivityCategory.WATER, "Backstroke", "General"),
        PhysicalActivity("18280", "蝶泳", "高强度", 13.8, ActivityCategory.WATER, "Butterfly", "Vigorous"),
        PhysicalActivity("18350", "游泳（踩水）", "中等强度", 3.5, ActivityCategory.WATER, "Swimming (Treading Water)", "Moderate effort"),
        PhysicalActivity("18100", "皮划艇", "中等强度", 5.0, ActivityCategory.WATER, "Kayaking", "Moderate effort"),
        PhysicalActivity("18150", "赛艇 / 划船", "户外划船", 7.0, ActivityCategory.WATER, "Rowing", "Outdoor"),
        PhysicalActivity("18220", "冲浪", "一般", 3.0, ActivityCategory.WATER, "Surfing", "General"),
        PhysicalActivity("18210", "浮潜", "一般", 5.0, ActivityCategory.WATER, "Snorkeling", "General"),
        PhysicalActivity("18225", "浆板 (SUP)", "站立划板", 6.0, ActivityCategory.WATER, "Paddleboarding", "Standing"),
        PhysicalActivity("18228", "龙舟", "团队竞渡", 7.0, ActivityCategory.WATER, "Dragon Boat", "Team paddling"),
        PhysicalActivity("18360", "水球", "一般", 10.0, ActivityCategory.WATER, "Water Polo", "General"),
        PhysicalActivity("18120", "帆船", "休闲", 3.0, ActivityCategory.WATER, "Sailing", "Leisure"),
        PhysicalActivity("18130", "帆板 / 风筝冲浪", "水上滑行", 5.0, ActivityCategory.WATER, "Windsurfing / Kitesurfing", "General"),
        PhysicalActivity("18020", "水肺潜水", "一般", 7.0, ActivityCategory.WATER, "Scuba Diving", "General"),
        PhysicalActivity("18030", "自由潜水", "闭气潜泳", 4.0, ActivityCategory.WATER, "Freediving", "Breath-hold"),
        PhysicalActivity("18040", "漂流", "激流/休闲", 4.0, ActivityCategory.WATER, "Rafting", "General"),
        PhysicalActivity("18050", "花样游泳", "水中技巧", 8.0, ActivityCategory.WATER, "Artistic Swimming", "General"),

        // Sports (球类与竞技)
        PhysicalActivity("15030", "羽毛球", "社交单双打", 5.5, ActivityCategory.SPORT, "Badminton", "Social singles or doubles"),
        PhysicalActivity("15020", "羽毛球（竞技）", "高强度比赛", 7.0, ActivityCategory.SPORT, "Badminton (Competitive)", "Competitive"),
        PhysicalActivity("15055", "篮球", "一般/投篮练习", 6.0, ActivityCategory.SPORT, "Basketball", "General"),
        PhysicalActivity("15040", "篮球（比赛）", "全场对抗", 8.0, ActivityCategory.SPORT, "Basketball (Game)", "Full court"),
        PhysicalActivity("15660", "乒乓球", "一般", 4.0, ActivityCategory.SPORT, "Table Tennis", "General"),
        PhysicalActivity("15675", "网球", "一般/单双打", 7.3, ActivityCategory.SPORT, "Tennis", "General"),
        PhysicalActivity("15678", "网球（双打）", "休闲双打", 4.5, ActivityCategory.SPORT, "Tennis (Doubles)", "Casual doubles"),
        PhysicalActivity("15230", "足球", "一般/比赛", 8.0, ActivityCategory.SPORT, "Soccer / Football", "General"),
        PhysicalActivity("15610", "足球（休闲）", "轻松踢球", 7.0, ActivityCategory.SPORT, "Soccer (Casual)", "Casual"),
        PhysicalActivity("15235", "室内五人制足球", "快节奏对抗", 8.0, ActivityCategory.SPORT, "Futsal", "Indoor 5-a-side"),
        PhysicalActivity("15710", "排球", "非竞技", 4.0, ActivityCategory.SPORT, "Volleyball", "Non-competitive"),
        PhysicalActivity("15720", "沙滩排球", "一般", 8.0, ActivityCategory.SPORT, "Beach Volleyball", "General"),
        PhysicalActivity("15740", "匹克球", "一般", 4.8, ActivityCategory.SPORT, "Pickleball", "General"),
        PhysicalActivity("15652", "壁球", "一般", 7.3, ActivityCategory.SPORT, "Squash / Racquetball", "General"),
        PhysicalActivity("15255", "高尔夫", "一般步行挥杆", 4.8, ActivityCategory.SPORT, "Golf", "General"),
        PhysicalActivity("15080", "台球 / 斯诺克", "休闲", 2.5, ActivityCategory.SPORT, "Billiards / Snooker", "Leisure"),
        PhysicalActivity("15090", "保龄球", "一般", 3.0, ActivityCategory.SPORT, "Bowling", "General"),
        PhysicalActivity("15010", "射箭", "一般", 4.3, ActivityCategory.SPORT, "Archery", "General"),
        PhysicalActivity("15240", "飞盘 / 休闲投接", "一般", 3.8, ActivityCategory.SPORT, "Frisbee", "General"),
        PhysicalActivity("15245", "极限飞盘（对抗）", "跑动比赛", 8.0, ActivityCategory.SPORT, "Ultimate Frisbee", "Competitive"),
        PhysicalActivity("15100", "拳击（实战）", "比赛/对练", 12.8, ActivityCategory.SPORT, "Boxing (Sparring)", "In ring / spar"),
        PhysicalActivity("15110", "拳击（沙袋/搏击）", "沙袋训练", 5.5, ActivityCategory.SPORT, "Boxing (Bag)", "Punching bag"),
        PhysicalActivity("15115", "搏击操 / 泰拳", "高强度有氧搏击", 8.5, ActivityCategory.SPORT, "Kickboxing / Muay Thai", "Cardio kickboxing"),
        PhysicalActivity("15425", "武术（慢速）", "套路练习", 5.3, ActivityCategory.SPORT, "Martial Arts (Slow)", "Slower pace"),
        PhysicalActivity("15430", "跆拳道 / 空手道 / 柔道", "中等强度对抗", 10.3, ActivityCategory.SPORT, "Taekwondo / Karate / Judo", "Moderate pace"),
        PhysicalActivity("15435", "综合格斗 (MMA)", "高强度对抗", 10.0, ActivityCategory.SPORT, "MMA", "Mixed martial arts"),
        PhysicalActivity("15440", "巴西柔术", "地面缠斗", 9.0, ActivityCategory.SPORT, "Brazilian Jiu-Jitsu", "Grappling"),
        PhysicalActivity("15210", "击剑", "一般", 6.0, ActivityCategory.SPORT, "Fencing", "General"),
        PhysicalActivity("15730", "摔跤", "一般", 6.0, ActivityCategory.SPORT, "Wrestling", "General"),
        PhysicalActivity("15320", "手球", "一般", 12.0, ActivityCategory.SPORT, "Handball", "General"),
        PhysicalActivity("15360", "冰球", "一般", 8.0, ActivityCategory.SPORT, "Ice Hockey", "General"),
        PhysicalActivity("15560", "橄榄球", "竞技", 8.3, ActivityCategory.SPORT, "Rugby / Football", "Competitive"),
        PhysicalActivity("15620", "棒球 / 垒球", "一般", 5.0, ActivityCategory.SPORT, "Baseball / Softball", "General"),
        PhysicalActivity("15170", "板球", "一般", 4.8, ActivityCategory.SPORT, "Cricket", "General"),
        PhysicalActivity("15270", "板式网球 (Padel)", "双打对抗", 6.0, ActivityCategory.SPORT, "Padel", "General"),
        PhysicalActivity("15275", "毽球 / 踢毽子", "传统球类", 4.5, ActivityCategory.SPORT, "Shuttlecock (Jianzi)", "Traditional"),
        PhysicalActivity("15190", "飞镖", "休闲站立", 2.5, ActivityCategory.SPORT, "Darts", "Leisure"),
        PhysicalActivity("15300", "门球 / 槌球", "轻度休闲", 3.3, ActivityCategory.SPORT, "Croquet / Gateball", "Leisure"),
        PhysicalActivity("15310", "藤球", "脚法对抗", 6.0, ActivityCategory.SPORT, "Sepak Takraw", "General"),
        PhysicalActivity("15330", "曲棍球", "草地对抗", 7.8, ActivityCategory.SPORT, "Field Hockey", "General"),
        PhysicalActivity("15335", "长曲棍球", "奔跑对抗", 8.0, ActivityCategory.SPORT, "Lacrosse", "General"),

        // Dance & Aerobics (舞蹈与操课)
        PhysicalActivity("03015", "有氧舞蹈 / 健身操", "一般强度", 7.3, ActivityCategory.DANCE, "Aerobic Dance", "General"),
        PhysicalActivity("03012", "广场舞", "轻至中等强度", 4.5, ActivityCategory.DANCE, "Square Dance", "Light-to-moderate"),
        PhysicalActivity("03016", "尊巴 (Zumba)", "燃脂舞操", 7.0, ActivityCategory.DANCE, "Zumba", "General"),
        PhysicalActivity("03017", "街舞 / 爵士舞", "中高强度", 6.5, ActivityCategory.DANCE, "Hip-Hop / Jazz Dance", "Moderate-vigorous"),
        PhysicalActivity("03020", "拉丁舞 / 交谊舞", "快步/中等", 5.5, ActivityCategory.DANCE, "Latin / Ballroom Dance", "Moderate"),
        PhysicalActivity("03022", "国标舞 / 华尔兹", "优雅中低强度", 3.5, ActivityCategory.DANCE, "Waltz / Standard Dance", "Light-moderate"),
        PhysicalActivity("03025", "肚皮舞 / 民族舞", "一般", 4.5, ActivityCategory.DANCE, "Belly / Folk Dance", "General"),
        PhysicalActivity("03028", "古典舞 / 中国舞", "柔韧与律动", 4.8, ActivityCategory.DANCE, "Classical Chinese Dance", "General"),
        PhysicalActivity("03030", "芭蕾 / 现代舞", "一般训练", 5.0, ActivityCategory.DANCE, "Ballet / Contemporary", "General"),
        PhysicalActivity("03035", "踢踏舞", "节奏脚法", 4.8, ActivityCategory.DANCE, "Tap Dance", "General"),
        PhysicalActivity("03040", "踏板操", "有氧踏板", 8.5, ActivityCategory.DANCE, "Step Aerobics", "General"),
        PhysicalActivity("03045", "莱美搏击 / BodyCombat", "团体燃脂操课", 8.0, ActivityCategory.DANCE, "BodyCombat / Cardio Class", "Group fitness"),
        PhysicalActivity("03050", "健身舞（燃脂操）", "居家跟练", 6.0, ActivityCategory.DANCE, "Cardio Dance Workout", "Home follow-along"),
        PhysicalActivity("03055", "钢管舞 / 力量舞", "核心与上肢", 5.5, ActivityCategory.DANCE, "Pole Dance", "Strength & core"),

        // Winter & Leisure (冰雪与休闲)
        PhysicalActivity("19030", "滑冰", "一般", 7.0, ActivityCategory.OTHER, "Ice Skating", "General"),
        PhysicalActivity("19035", "花样滑冰", "技巧滑行", 5.5, ActivityCategory.OTHER, "Figure Skating", "General"),
        PhysicalActivity("19040", "短道速滑 / 速度滑冰", "高强度", 9.0, ActivityCategory.OTHER, "Speed Skating", "Vigorous"),
        PhysicalActivity("19075", "滑雪（双板）", "一般", 7.0, ActivityCategory.OTHER, "Alpine Skiing", "General"),
        PhysicalActivity("19078", "单板滑雪", "一般", 5.3, ActivityCategory.OTHER, "Snowboarding", "General"),
        PhysicalActivity("19080", "越野滑雪", "一般", 7.0, ActivityCategory.OTHER, "Cross-Country Skiing", "General"),
        PhysicalActivity("19190", "雪地徒步", "一般", 5.3, ActivityCategory.OTHER, "Snowshoeing", "General"),
        PhysicalActivity("19100", "雪橇 / 冰车", "休闲滑行", 4.0, ActivityCategory.OTHER, "Sledding", "Leisure"),
        PhysicalActivity("15580", "滑板 / 陆冲", "一般", 5.0, ActivityCategory.OTHER, "Skateboarding", "General"),
        PhysicalActivity("15585", "长板", "街滑巡航", 4.5, ActivityCategory.OTHER, "Longboarding", "Cruising"),
        PhysicalActivity("15590", "轮滑", "一般", 7.0, ActivityCategory.OTHER, "Roller Skating", "General"),
        PhysicalActivity("15592", "直排轮滑", "休闲速度", 7.5, ActivityCategory.OTHER, "Inline Skating", "Casual pace"),
        PhysicalActivity("15340", "骑马", "一般", 5.5, ActivityCategory.OTHER, "Horseback Riding", "General"),
        PhysicalActivity("15700", "蹦床", "一般", 3.5, ActivityCategory.OTHER, "Trampoline", "General"),
        PhysicalActivity("04001", "钓鱼", "岸边垂钓", 2.0, ActivityCategory.OTHER, "Fishing", "Leisure"),
        PhysicalActivity("05040", "做家务", "打扫、拖地、整理", 3.3, ActivityCategory.OTHER, "Housework", "Cleaning / mopping"),
        PhysicalActivity("05045", "搬运 / 整理物品", "中等体力", 4.5, ActivityCategory.OTHER, "Moving / Lifting", "Moderate"),
        PhysicalActivity("08050", "园艺劳动", "一般", 3.8, ActivityCategory.OTHER, "Gardening", "General"),
        PhysicalActivity("15285", "放风筝", "休闲活动", 2.5, ActivityCategory.OTHER, "Kite Flying", "Leisure"),
        PhysicalActivity("15290", "抖空竹 / 抽陀螺", "传统户外活动", 3.5, ActivityCategory.OTHER, "Diabolo / Spinning Top", "Traditional"),
        PhysicalActivity("15552", "拔河", "团队对抗", 5.0, ActivityCategory.OTHER, "Tug of War", "Group"),
        PhysicalActivity("09010", "体感游戏 / 健身环", "中度互动运动", 4.5, ActivityCategory.OTHER, "Exergaming / Ring Fit", "Interactive fitness"),
        PhysicalActivity("15000", "滑翔伞 / 热气球", "户外休闲", 3.0, ActivityCategory.OTHER, "Paragliding", "Outdoor leisure")
    )

    private val searchAliases: Map<String, List<String>> = mapOf(
        "单车" to listOf("骑行", "动感单车", "自行车"),
        "自行车" to listOf("骑行"),
        "撸铁" to listOf("力量训练", "器械", "哑铃", "杠铃"),
        "举铁" to listOf("力量训练", "杠铃", "哑铃"),
        "哑铃" to listOf("力量训练"),
        "爬楼" to listOf("爬楼梯", "楼梯机"),
        "操" to listOf("健身操", "尊巴", "踏板操", "搏击操", "有氧舞蹈", "健身舞"),
        "跳操" to listOf("健身舞", "健身操", "尊巴", "有氧舞蹈"),
        "平板" to listOf("核心训练"),
        "腹肌" to listOf("核心训练", "腹肌训练", "健腹轮"),
        "俯卧撑" to listOf("徒手健身", "俯卧撑"),
        "健身环" to listOf("体感游戏"),
        "拳击" to listOf("搏击"),
        "跑步机" to listOf("室内跑步"),
        "快走" to listOf("健走"),
        "慢走" to listOf("散步", "步行"),
        "踢球" to listOf("足球"),
        "打球" to listOf("羽毛球", "篮球", "乒乓球", "网球", "排球"),
        "打铁" to listOf("力量训练")
    )

    fun getAllActivities(): List<PhysicalActivity> = allActivities

    fun findByName(name: String): PhysicalActivity? {
        val q = name.trim()
        if (q.isEmpty()) return null
        return allActivities.firstOrNull {
            it.name == q || it.nameEn.equals(q, ignoreCase = true)
        } ?: allActivities.firstOrNull {
            it.name.contains(q, ignoreCase = true) || it.nameEn.contains(q, ignoreCase = true)
        }
    }

    fun searchActivities(query: String): List<PhysicalActivity> {
        val q = query.trim()
        if (q.isBlank()) return allActivities
        val expanded = buildList {
            add(q)
            searchAliases[q]?.forEach { add(it) }
        }.distinct()
        return allActivities.filter { act ->
            expanded.any { term ->
                act.name.contains(term, ignoreCase = true) ||
                    act.description.contains(term, ignoreCase = true) ||
                    act.category.displayName.contains(term, ignoreCase = true) ||
                    act.nameEn.contains(term, ignoreCase = true) ||
                    act.descriptionEn.contains(term, ignoreCase = true) ||
                    act.category.displayNameEn.contains(term, ignoreCase = true)
            }
        }
    }
}
