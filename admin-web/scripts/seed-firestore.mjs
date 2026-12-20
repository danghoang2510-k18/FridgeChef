import fs from "node:fs";
import path from "node:path";
import process from "node:process";

const PROJECT_ID = "gen-lang-client-0719923142";
const DATABASE_ID = "ai-studio-android-9504733b-fa33-45c6-b7d2-bf289c3877ea";
const MAX_BATCH_OPS = 400;

const args = process.argv.slice(2);
const isDryRun = args.includes("--dry-run");
const isClean = args.includes("--clean");
const keyFlagIdx = args.indexOf("--key");
const keyPathArg = keyFlagIdx >= 0 ? args[keyFlagIdx + 1] : undefined;

// 10 realistic Vietnamese home-cook users (deterministic IDs for idempotency)
const USERS = [
  {
    uid: "seed_user_01",
    displayName: "Nguyễn Minh Anh",
    bio: "Yêu bếp nhà và các món cơm gia đình miền Bắc.",
    levelTitle: "Bếp trưởng gia đình",
    savedCount: 18,
    aiScansCount: 24,
    badge: "Bếp trưởng",
  },
  {
    uid: "seed_user_02",
    displayName: "Trần Quốc Bảo",
    bio: "Mê nấu món kho, món nướng cuối tuần cho cả nhà.",
    levelTitle: "Đầu bếp tại gia",
    savedCount: 12,
    aiScansCount: 16,
    badge: "Chuyên gia kho",
  },
  {
    uid: "seed_user_03",
    displayName: "Lê Thu Hà",
    bio: "Nấu ăn healthy, ít dầu mỡ, ưu tiên rau củ tươi.",
    levelTitle: "Bếp xanh",
    savedCount: 22,
    aiScansCount: 31,
    badge: "Healthy Cook",
  },
  {
    uid: "seed_user_04",
    displayName: "Phạm Gia Huy",
    bio: "Sinh viên tự nấu ăn tiết kiệm với tủ lạnh tối giản.",
    levelTitle: "Tân binh vào bếp",
    savedCount: 9,
    aiScansCount: 29,
    badge: "Săn món nhanh",
  },
  {
    uid: "seed_user_05",
    displayName: "Võ Ngọc Lan",
    bio: "Đam mê ẩm thực miền Tây: canh chua, cá kho tộ, bánh xèo.",
    levelTitle: "Bếp trưởng gia đình",
    savedCount: 27,
    aiScansCount: 19,
    badge: "Miền Tây chuẩn vị",
  },
  {
    uid: "seed_user_06",
    displayName: "Đặng Đức Thịnh",
    bio: "Thích thử nghiệm công thức xào nhanh 15 phút sau giờ làm.",
    levelTitle: "Đầu bếp tại gia",
    savedCount: 14,
    aiScansCount: 22,
    badge: "15 phút xong bữa",
  },
  {
    uid: "seed_user_07",
    displayName: "Bùi Khánh Linh",
    bio: "Bữa sáng đa dạng cho bé và cả nhà trước giờ đi học.",
    levelTitle: "Bếp ấm sáng nay",
    savedCount: 19,
    aiScansCount: 17,
    badge: "Bữa sáng ngon",
  },
  {
    uid: "seed_user_08",
    displayName: "Hoàng Tuấn Kiệt",
    bio: "Món ăn vặt, đồ nhâm nhi tự làm sạch và ngon hơn ngoài quán.",
    levelTitle: "Tín đồ ăn vặt",
    savedCount: 11,
    aiScansCount: 13,
    badge: "Vua ăn vặt",
  },
  {
    uid: "seed_user_09",
    displayName: "Ngô Thanh Thảo",
    bio: "Tối ưu nguyên liệu sẵn có, không để đồ ăn thừa trong tủ lạnh.",
    levelTitle: "Bếp trưởng gia đình",
    savedCount: 25,
    aiScansCount: 35,
    badge: "Zero Waste",
  },
  {
    uid: "seed_user_10",
    displayName: "Đỗ Hải Nam",
    bio: "Cuối tuần thích nấu lẩu nóng hổi và canh thanh mát.",
    levelTitle: "Đầu bếp tại gia",
    savedCount: 15,
    aiScansCount: 20,
    badge: "Tín đồ canh lẩu",
  },
];

// 50 unique Vietnamese recipes (10 per category across 5 categories)
// Each user owns exactly 5 recipes (one from each category for balanced variety)
const RECIPE_CATALOG = [
  // --- Món mặn (10) ---
  {
    title: "Thịt kho tàu nước dừa",
    category: "Món mặn",
    difficulty: "Trung bình",
    prepMinutes: 20,
    cookMinutes: 55,
    servings: 4,
    calories: 520,
    rating: 4.9,
    matchPercent: 95,
    source: "catalog",
    story: "Món mặn kinh điển ngày thường và dịp Tết, thịt ba chỉ mềm rục thấm vị nước dừa tươi.",
    aiTip: "Thắng nước màu bằng đường thốt nốt lửa nhỏ để màu cánh gián đẹp và không đắng.",
    tags: ["món mặn", "cơm nhà", "truyền thống"],
    ingredients: [
      { name: "Thịt ba chỉ", amount: "500", unit: "g" },
      { name: "Trứng vịt", amount: "6", unit: "quả" },
      { name: "Nước dừa tươi", amount: "400", unit: "ml" },
      { name: "Nước mắm", amount: "3", unit: "muỗng canh" },
      { name: "Hành tím băm", amount: "2", unit: "muỗng canh" },
    ],
  },
  {
    title: "Cá lóc kho tộ tiêu xanh",
    category: "Món mặn",
    difficulty: "Trung bình",
    prepMinutes: 15,
    cookMinutes: 35,
    servings: 3,
    calories: 380,
    rating: 4.8,
    matchPercent: 92,
    source: "user",
    story: "Cá lóc kho trong nồi đất cùng tóp mỡ và tiêu xanh thơm nồng, cực kỳ tốn cơm.",
    aiTip: "Ướp cá với nước mắm và đường 20 phút trước khi kho để thớ thịt săn chắc hơn.",
    tags: ["cá kho", "miền Tây", "đưa cơm"],
    ingredients: [
      { name: "Cá lóc cắt khúc", amount: "450", unit: "g" },
      { name: "Tiêu xanh", amount: "2", unit: "nhánh" },
      { name: "Thịt ba chỉ", amount: "100", unit: "g" },
      { name: "Nước mắm", amount: "2.5", unit: "muỗng canh" },
      { name: "Ớt hiểm", amount: "2", unit: "trái" },
    ],
  },
  {
    title: "Sườn non ram mặn ngọt",
    category: "Món mặn",
    difficulty: "Dễ",
    prepMinutes: 15,
    cookMinutes: 30,
    servings: 3,
    calories: 460,
    rating: 4.7,
    matchPercent: 90,
    source: "ai",
    story: "Sườn non vàng cạnh, áo đều lớp sốt mặn ngọt óng ánh với tỏi phi thơm lừng.",
    aiTip: "Chần sườn sơ 2 phút với gừng để loại mùi hôi rồi mới đem chiên sơ và ram.",
    tags: ["sườn non", "món mặn", "nhanh gọn"],
    ingredients: [
      { name: "Sườn non", amount: "500", unit: "g" },
      { name: "Tỏi băm", amount: "1.5", unit: "muỗng canh" },
      { name: "Nước mắm", amount: "2", unit: "muỗng canh" },
      { name: "Đường nâu", amount: "1.5", unit: "muỗng canh" },
      { name: "Hành lá", amount: "2", unit: "nhánh" },
    ],
  },
  {
    title: "Gà kho gừng sả ớt",
    category: "Món mặn",
    difficulty: "Dễ",
    prepMinutes: 15,
    cookMinutes: 25,
    servings: 3,
    calories: 410,
    rating: 4.6,
    matchPercent: 94,
    source: "user",
    story: "Thịt gà ta săn chắc kho với gừng già và sả đập dập ấm bụng cho ngày mưa.",
    aiTip: "Xào sả gừng dậy mùi trước khi cho gà vào đảo để thịt thơm sâu từ bên trong.",
    tags: ["gà kho", "ấm bụng", "cơm tối"],
    ingredients: [
      { name: "Đùi gà chặt miếng", amount: "500", unit: "g" },
      { name: "Gừng tươi thái sợi", amount: "30", unit: "g" },
      { name: "Sả cây", amount: "2", unit: "cây" },
      { name: "Nước mắm", amount: "2", unit: "muỗng canh" },
      { name: "Tiêu xay", amount: "0.5", unit: "muỗng cà phê" },
    ],
  },
  {
    title: "Đậu hũ nhồi thịt sốt cà chua",
    category: "Món mặn",
    difficulty: "Trung bình",
    prepMinutes: 20,
    cookMinutes: 20,
    servings: 4,
    calories: 320,
    rating: 4.8,
    matchPercent: 96,
    source: "ai",
    story: "Đậu hũ béo mềm nhồi thịt mộc nhĩ, rim trong sốt cà chua sánh nhẹ vừa miệng.",
    aiTip: "Úp mặt thịt xuống chảo áp trước 2 phút để nhân bám chắc vào đậu khi sốt.",
    tags: ["đậu hũ", "tiết kiệm", "gia đình"],
    ingredients: [
      { name: "Đậu hũ trắng", amount: "4", unit: "bìa" },
      { name: "Thịt nạc xay", amount: "200", unit: "g" },
      { name: "Cà chua chín", amount: "3", unit: "quả" },
      { name: "Nấm mèo ngâm nở", amount: "20", unit: "g" },
      { name: "Hành lá", amount: "3", unit: "nhánh" },
    ],
  },
  {
    title: "Thịt ba chỉ rang cháy cạnh",
    category: "Món mặn",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 20,
    servings: 3,
    calories: 490,
    rating: 4.7,
    matchPercent: 98,
    source: "user",
    story: "Bữa cơm Bắc giản dị với ba chỉ xém cạnh, hành hoa thơm và chút mắm tiêu.",
    aiTip: "Đảo thịt lửa vừa không thêm dầu để mỡ tự tiết ra giúp thịt giòn bên ngoài.",
    tags: ["miền Bắc", "nhanh", "đưa cơm"],
    ingredients: [
      { name: "Thịt ba chỉ", amount: "400", unit: "g" },
      { name: "Hành tím", amount: "3", unit: "củ" },
      { name: "Nước mắm", amount: "1.5", unit: "muỗng canh" },
      { name: "Đường", amount: "1", unit: "muỗng cà phê" },
      { name: "Hành lá", amount: "2", unit: "nhánh" },
    ],
  },
  {
    title: "Tôm rim thịt ba chỉ",
    category: "Món mặn",
    difficulty: "Dễ",
    prepMinutes: 15,
    cookMinutes: 20,
    servings: 3,
    calories: 370,
    rating: 4.8,
    matchPercent: 91,
    source: "user",
    story: "Tôm đất đỏ au giòn vỏ quyện cùng thịt ba chỉ béo ngậy, vị mặn ngọt hài hòa.",
    aiTip: "Lấy chỉ lưng tôm và để ráo nước thật kỹ trước khi rim để tôm không bị tanh.",
    tags: ["hải sản", "món mặn", "cơm nhà"],
    ingredients: [
      { name: "Tôm tươi", amount: "300", unit: "g" },
      { name: "Thịt ba chỉ", amount: "150", unit: "g" },
      { name: "Hành tím băm", amount: "1", unit: "muỗng canh" },
      { name: "Nước mắm", amount: "2", unit: "muỗng canh" },
      { name: "Đường", amount: "1.5", unit: "muỗng canh" },
    ],
  },
  {
    title: "Trứng đúc thịt nấm hương",
    category: "Món mặn",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 15,
    servings: 3,
    calories: 290,
    rating: 4.5,
    matchPercent: 100,
    source: "ai",
    story: "Món ăn cứu cánh những ngày tủ lạnh chỉ còn trứng và ít thịt xay.",
    aiTip: "Chiên lửa nhỏ và đậy nắp 4 phút giúp mặt trong chín đều mà đáy không cháy.",
    tags: ["trứng", "dễ làm", "sinh viên"],
    ingredients: [
      { name: "Trứng gà", amount: "4", unit: "quả" },
      { name: "Thịt băm", amount: "120", unit: "g" },
      { name: "Nấm hương tươi", amount: "4", unit: "tai" },
      { name: "Hành lá", amount: "2", unit: "nhánh" },
      { name: "Nước mắm", amount: "1", unit: "muỗng canh" },
    ],
  },
  {
    title: "Bò lúc lắc tiêu đen",
    category: "Món mặn",
    difficulty: "Trung bình",
    prepMinutes: 15,
    cookMinutes: 12,
    servings: 3,
    calories: 430,
    rating: 4.9,
    matchPercent: 88,
    source: "user",
    story: "Thịt bò thăn mềm mọng đảo lửa lớn cùng ớt chuông giòn ngọt và hành tây.",
    aiTip: "Làm nóng chảo đến khi bốc khói nhẹ rồi mới cho bò vào đảo nhanh 2 phút.",
    tags: ["bò", "cuối tuần", "đãi khách"],
    ingredients: [
      { name: "Thịt thăn bò", amount: "350", unit: "g" },
      { name: "Ớt chuông đỏ vàng", amount: "1", unit: "quả" },
      { name: "Hành tây", amount: "0.5", unit: "củ" },
      { name: "Dầu hào", amount: "1.5", unit: "muỗng canh" },
      { name: "Tiêu đen xay thô", amount: "1", unit: "muỗng cà phê" },
    ],
  },
  {
    title: "Cá thu sốt cà chua thì là",
    category: "Món mặn",
    difficulty: "Dễ",
    prepMinutes: 12,
    cookMinutes: 25,
    servings: 3,
    calories: 360,
    rating: 4.7,
    matchPercent: 89,
    source: "catalog",
    story: "Khúc cá thu áp chảo vàng thơm hòa trong sốt cà chua đỏ au dậy mùi thì là.",
    aiTip: "Thêm thì là vào ngay lúc tắt bếp để giữ trọn hương thơm đặc trưng.",
    tags: ["cá thu", "thì là", "cơm gia đình"],
    ingredients: [
      { name: "Cá thu cắt lát", amount: "350", unit: "g" },
      { name: "Cà chua", amount: "3", unit: "quả" },
      { name: "Thì là", amount: "1", unit: "mớ nhỏ" },
      { name: "Hành tím", amount: "2", unit: "củ" },
      { name: "Nước mắm", amount: "1.5", unit: "muỗng canh" },
    ],
  },

  // --- Canh & Lẩu (10) ---
  {
    title: "Canh chua cá lóc miền Tây",
    category: "Món canh",
    difficulty: "Trung bình",
    prepMinutes: 20,
    cookMinutes: 25,
    servings: 4,
    calories: 240,
    rating: 4.9,
    matchPercent: 93,
    source: "catalog",
    story: "Nồi canh chua thanh vị me, thơm lừng ngò gai và rau om cùng bạc hà giòn mát.",
    aiTip: "Vớt bọt kỹ khi nấu cá và chỉ thả giá đỗ, rau thơm sau cùng để không bị nát.",
    tags: ["canh chua", "miền Tây", "thanh mát"],
    ingredients: [
      { name: "Cá lóc", amount: "400", unit: "g" },
      { name: "Dứa (thơm)", amount: "150", unit: "g" },
      { name: "Cà chua", amount: "2", unit: "quả" },
      { name: "Đậu bắp", amount: "6", unit: "trái" },
      { name: "Nước cốt me", amount: "3", unit: "muỗng canh" },
    ],
  },
  {
    title: "Canh sườn non hầm bí đỏ",
    category: "Món canh",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 40,
    servings: 4,
    calories: 280,
    rating: 4.7,
    matchPercent: 91,
    source: "user",
    story: "Nước dùng ngọt thanh tự nhiên từ sườn non và bí đỏ dẻo bùi, rất hợp cho bé.",
    aiTip: "Ninh sườn lửa liu riu không đậy kín nắp để nước canh trong veo.",
    tags: ["canh dinh dưỡng", "bí đỏ", "gia đình"],
    ingredients: [
      { name: "Sườn non", amount: "350", unit: "g" },
      { name: "Bí đỏ", amount: "300", unit: "g" },
      { name: "Hành ngò", amount: "2", unit: "nhánh" },
      { name: "Muối hạt", amount: "1", unit: "muỗng cà phê" },
      { name: "Tiêu xay", amount: "0.5", unit: "muỗng cà phê" },
    ],
  },
  {
    title: "Canh rau ngót thịt băm",
    category: "Món canh",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 12,
    servings: 3,
    calories: 150,
    rating: 4.6,
    matchPercent: 97,
    source: "user",
    story: "Món canh giải nhiệt quen thuộc, chỉ mất 15 phút từ sơ chế đến lúc dọn mâm.",
    aiTip: "Vò nhẹ lá rau ngót trước khi nấu giúp nước canh ngọt và lá mềm hơn.",
    tags: ["canh nhanh", "giải nhiệt", "healthy"],
    ingredients: [
      { name: "Rau ngót tuốt lá", amount: "1", unit: "bó" },
      { name: "Thịt heo băm", amount: "120", unit: "g" },
      { name: "Hành tím", amount: "1", unit: "củ" },
      { name: "Nước mắm", amount: "1", unit: "muỗng canh" },
    ],
  },
  {
    title: "Canh khổ qua nhồi thịt",
    category: "Món canh",
    difficulty: "Trung bình",
    prepMinutes: 20,
    cookMinutes: 35,
    servings: 4,
    calories: 210,
    rating: 4.8,
    matchPercent: 89,
    source: "catalog",
    story: "Khổ qua mềm thanh không quá đắng, nhân thịt giòn thơm nấm mèo và miến.",
    aiTip: "Cạo sạch màng trắng bên trong ruột khổ qua để giảm bớt vị đắng gắt.",
    tags: ["canh truyền thống", "thanh nhiệt", "cơm nhà"],
    ingredients: [
      { name: "Khổ qua (mướp đắng)", amount: "3", unit: "quả" },
      { name: "Thịt nạc xay", amount: "200", unit: "g" },
      { name: "Giò sống", amount: "100", unit: "g" },
      { name: "Nấm mèo", amount: "15", unit: "g" },
      { name: "Hành lá", amount: "3", unit: "nhánh" },
    ],
  },
  {
    title: "Canh nghêu nấu thì là chua nhẹ",
    category: "Món canh",
    difficulty: "Dễ",
    prepMinutes: 15,
    cookMinutes: 15,
    servings: 3,
    calories: 140,
    rating: 4.8,
    matchPercent: 90,
    source: "ai",
    story: "Vị ngọt thanh của nghêu biển hòa cùng cà chua, dứa và hương thì là dịu nhẹ.",
    aiTip: "Ngâm nghêu nước muối loãng kèm vài lát ớt 30 phút để nghêu nhả sạch cát.",
    tags: ["nghêu", "giải ngấy", "mùa hè"],
    ingredients: [
      { name: "Nghêu tươi", amount: "500", unit: "g" },
      { name: "Cà chua", amount: "2", unit: "quả" },
      { name: "Dứa", amount: "100", unit: "g" },
      { name: "Thì là & hành lá", amount: "1", unit: "mớ nhỏ" },
      { name: "Gừng thái sợi", amount: "10", unit: "g" },
    ],
  },
  {
    title: "Lẩu Thái hải sản chua cay",
    category: "Món canh",
    difficulty: "Trung bình",
    prepMinutes: 25,
    cookMinutes: 30,
    servings: 4,
    calories: 440,
    rating: 4.9,
    matchPercent: 86,
    source: "user",
    story: "Nước lẩu đỏ cam bắt mắt, thơm nức riềng sả lá chanh chuẩn vị tụ tập cuối tuần.",
    aiTip: "Phi thơm sả riềng cùng sa tế trước khi đổ nước xương sẽ dậy mùi hơn hẳn.",
    tags: ["lẩu", "cuối tuần", "hải sản"],
    ingredients: [
      { name: "Tôm tươi", amount: "250", unit: "g" },
      { name: "Mực ống", amount: "200", unit: "g" },
      { name: "Nấm kim châm", amount: "150", unit: "g" },
      { name: "Sả cây & riềng", amount: "50", unit: "g" },
      { name: "Lá chanh", amount: "5", unit: "lá" },
    ],
  },
  {
    title: "Lẩu gà lá é Đà Lạt",
    category: "Món canh",
    difficulty: "Trung bình",
    prepMinutes: 20,
    cookMinutes: 35,
    servings: 4,
    calories: 390,
    rating: 4.8,
    matchPercent: 84,
    source: "user",
    story: "Nước lẩu thanh ngọt cay dịu ớt xiêm xanh, ăn kèm lá é thơm mát và măng tươi.",
    aiTip: "Nhúng lá é vừa chín tới rồi thưởng thức ngay để giữ vị the thơm đặc trưng.",
    tags: ["lẩu gà", "Đà Lạt", "ấm nóng"],
    ingredients: [
      { name: "Thịt gà ta", amount: "600", unit: "g" },
      { name: "Lá é tươi", amount: "150", unit: "g" },
      { name: "Măng tươi luộc", amount: "200", unit: "g" },
      { name: "Ớt xiêm xanh", amount: "10", unit: "trái" },
      { name: "Nấm bào ngư", amount: "150", unit: "g" },
    ],
  },
  {
    title: "Canh cải bó xôi đậu hũ non",
    category: "Món canh",
    difficulty: "Dễ",
    prepMinutes: 8,
    cookMinutes: 10,
    servings: 3,
    calories: 120,
    rating: 4.5,
    matchPercent: 95,
    source: "ai",
    story: "Món canh thanh nhẹ, giàu sắt và vitamin, rất hợp khi cần bữa ăn ít calo.",
    aiTip: "Cắt đậu hũ non thành khối vừa ăn và hạn chế khuấy mạnh sau khi cho vào nồi.",
    tags: ["healthy", "ít calo", "chay"],
    ingredients: [
      { name: "Cải bó xôi", amount: "200", unit: "g" },
      { name: "Đậu hũ non", amount: "1", unit: "cây" },
      { name: "Nấm hương", amount: "4", unit: "tai" },
      { name: "Gừng lát", amount: "3", unit: "lát" },
    ],
  },
  {
    title: "Canh bầu nấu tôm tươi",
    category: "Món canh",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 12,
    servings: 3,
    calories: 135,
    rating: 4.6,
    matchPercent: 94,
    source: "user",
    story: "Vị ngọt mát của bầu non quyện cùng tôm tươi giã dập ăn rất nhẹ bụng.",
    aiTip: "Giã dập tôm thay vì để nguyên con sẽ giúp nước canh đậm ngọt hơn.",
    tags: ["canh mát", "đơn giản", "mùa hè"],
    ingredients: [
      { name: "Bầu non", amount: "1", unit: "quả nhỏ" },
      { name: "Tôm tươi", amount: "150", unit: "g" },
      { name: "Hành lá", amount: "2", unit: "nhánh" },
      { name: "Nước mắm", amount: "1", unit: "muỗng canh" },
    ],
  },
  {
    title: "Lẩu nấm thập cẩm thanh đạm",
    category: "Món canh",
    difficulty: "Dễ",
    prepMinutes: 15,
    cookMinutes: 25,
    servings: 4,
    calories: 260,
    rating: 4.7,
    matchPercent: 87,
    source: "ai",
    story: "Nước dùng ninh từ củ cải trắng, bắp Mỹ và cà rốt ngọt thanh tự nhiên.",
    aiTip: "Thêm vài quả kỷ tử và táo đỏ khô để nước lẩu thơm dịu kiểu dưỡng sinh.",
    tags: ["lẩu nấm", "healthy", "chay mặn đều dùng"],
    ingredients: [
      { name: "Nấm đùi gà", amount: "150", unit: "g" },
      { name: "Nấm kim châm", amount: "150", unit: "g" },
      { name: "Bắp Mỹ", amount: "1", unit: "trái" },
      { name: "Cà rốt", amount: "1", unit: "củ" },
      { name: "Cải thảo", amount: "250", unit: "g" },
    ],
  },

  // --- Món xào (10) ---
  {
    title: "Rau muống xào tỏi xanh giòn",
    category: "Món xào",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 6,
    servings: 3,
    calories: 140,
    rating: 4.8,
    matchPercent: 99,
    source: "user",
    story: "Món xào quốc dân xanh mướt, giòn rụm và thơm nức mùi tỏi phi.",
    aiTip: "Chần rau qua nước sôi có chút muối rồi ngâm nước đá trước khi xào lửa lớn.",
    tags: ["rau xào", "5 phút", "quốc dân"],
    ingredients: [
      { name: "Rau muống", amount: "1", unit: "bó" },
      { name: "Tỏi đập dập", amount: "1", unit: "củ" },
      { name: "Dầu hào", amount: "1", unit: "muỗng canh" },
      { name: "Dầu ăn", amount: "2", unit: "muỗng canh" },
    ],
  },
  {
    title: "Thịt bò xào hành tây cần tỏi",
    category: "Món xào",
    difficulty: "Dễ",
    prepMinutes: 12,
    cookMinutes: 10,
    servings: 3,
    calories: 340,
    rating: 4.7,
    matchPercent: 93,
    source: "user",
    story: "Thịt bò mềm ngọt, hành tây chín tới giữ độ giòn nhẹ quyện mùi cần tây.",
    aiTip: "Thái thịt bò thật mỏng ngang thớ và xào riêng trước khi trộn chung với rau.",
    tags: ["bò xào", "cơm tối", "nhanh"],
    ingredients: [
      { name: "Thịt bò thăn", amount: "250", unit: "g" },
      { name: "Hành tây", amount: "1", unit: "củ" },
      { name: "Cần tây", amount: "100", unit: "g" },
      { name: "Tỏi băm", amount: "1", unit: "muỗng canh" },
      { name: "Dầu hào", amount: "1", unit: "muỗng canh" },
    ],
  },
  {
    title: "Thịt heo xào cà rốt đậu cô ve",
    category: "Món xào",
    difficulty: "Dễ",
    prepMinutes: 12,
    cookMinutes: 12,
    servings: 3,
    calories: 320,
    rating: 4.6,
    matchPercent: 96,
    source: "catalog",
    story: "Đĩa xào đầy màu sắc, cân bằng đạm và chất xơ cho bữa cơm văn phòng.",
    aiTip: "Cắt cà rốt mỏng đều tay để chín cùng lúc với đậu cô ve.",
    tags: ["món xào", "cân bằng", "bữa trưa"],
    ingredients: [
      { name: "Thịt nạc vai", amount: "220", unit: "g" },
      { name: "Cà rốt", amount: "1", unit: "củ" },
      { name: "Đậu cô ve", amount: "150", unit: "g" },
      { name: "Hành tím", amount: "1", unit: "củ" },
      { name: "Nước tương", amount: "1.5", unit: "muỗng canh" },
    ],
  },
  {
    title: "Mực xào dứa cà chua cần tây",
    category: "Món xào",
    difficulty: "Trung bình",
    prepMinutes: 15,
    cookMinutes: 12,
    servings: 3,
    calories: 270,
    rating: 4.8,
    matchPercent: 88,
    source: "user",
    story: "Mực tươi giòn sần sật hòa cùng vị chua ngọt tự nhiên của dứa và cà chua.",
    aiTip: "Không xào mực quá 3 phút kẻo bị dai và ra nhiều nước.",
    tags: ["mực xào", "chua ngọt", "hải sản"],
    ingredients: [
      { name: "Mực ống tươi", amount: "300", unit: "g" },
      { name: "Dứa", amount: "150", unit: "g" },
      { name: "Cà chua", amount: "2", unit: "quả" },
      { name: "Cần tây", amount: "80", unit: "g" },
      { name: "Gừng lát", amount: "4", unit: "lát" },
    ],
  },
  {
    title: "Cải thìa xào nấm đông cô dầu hào",
    category: "Món xào",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 10,
    servings: 3,
    calories: 165,
    rating: 4.7,
    matchPercent: 94,
    source: "ai",
    story: "Đĩa rau xào kiểu Hoa bóng đẹp, nấm đông cô mềm thơm sốt dầu hào đậm đà.",
    aiTip: "Pha chút bột bắp loãng vào sốt dầu hào để nước sốt bám đều lên cọng cải.",
    tags: ["rau nấm", "healthy", "kiểu Hoa"],
    ingredients: [
      { name: "Cải thìa", amount: "350", unit: "g" },
      { name: "Nấm đông cô tươi", amount: "120", unit: "g" },
      { name: "Dầu hào", amount: "1.5", unit: "muỗng canh" },
      { name: "Tỏi băm", amount: "1", unit: "muỗng canh" },
      { name: "Bột bắp", amount: "0.5", unit: "muỗng canh" },
    ],
  },
  {
    title: "Lòng gà xào mướp hương",
    category: "Món xào",
    difficulty: "Trung bình",
    prepMinutes: 15,
    cookMinutes: 12,
    servings: 3,
    calories: 260,
    rating: 4.5,
    matchPercent: 85,
    source: "user",
    story: "Mướp hương ngọt mềm thơm dịu kết hợp cùng mề gà giòn sựt hấp dẫn.",
    aiTip: "Bóp lòng gà với muối và giấm loãng rồi rửa sạch để khử hoàn toàn mùi.",
    tags: ["dân dã", "cơm nhà", "mướp hương"],
    ingredients: [
      { name: "Lòng mề gà", amount: "250", unit: "g" },
      { name: "Mướp hương", amount: "2", unit: "quả" },
      { name: "Hành lá", amount: "2", unit: "nhánh" },
      { name: "Nước mắm", amount: "1", unit: "muỗng canh" },
    ],
  },
  {
    title: "Su su xào tỏi trứng gà",
    category: "Món xào",
    difficulty: "Dễ",
    prepMinutes: 12,
    cookMinutes: 10,
    servings: 3,
    calories: 190,
    rating: 4.4,
    matchPercent: 95,
    source: "ai",
    story: "Su su giòn ngọt xào cùng trứng gà béo bùi, rất hợp cho bữa tối nhẹ nhàng.",
    aiTip: "Gọt vỏ su su dưới vòi nước để không bị dính nhựa lên tay.",
    tags: ["tiết kiệm", "nhanh", "đơn giản"],
    ingredients: [
      { name: "Su su", amount: "2", unit: "quả" },
      { name: "Trứng gà", amount: "2", unit: "quả" },
      { name: "Tỏi băm", amount: "1", unit: "muỗng canh" },
      { name: "Nước mắm", amount: "1", unit: "muỗng canh" },
    ],
  },
  {
    title: "Miến xào hải sản thập cẩm",
    category: "Món xào",
    difficulty: "Trung bình",
    prepMinutes: 15,
    cookMinutes: 15,
    servings: 3,
    calories: 410,
    rating: 4.8,
    matchPercent: 86,
    source: "user",
    story: "Sợi miến dong tơi bóng không dính, quyện tôm mực và rau củ giòn ngọt.",
    aiTip: "Ngâm miến nước lạnh 10 phút thay vì nước nóng để sợi miến dai và không nát.",
    tags: ["miến xào", "đổi vị", "hải sản"],
    ingredients: [
      { name: "Miến dong", amount: "200", unit: "g" },
      { name: "Tôm tươi", amount: "150", unit: "g" },
      { name: "Mực", amount: "120", unit: "g" },
      { name: "Cà rốt thái sợi", amount: "80", unit: "g" },
      { name: "Nước tương", amount: "2", unit: "muỗng canh" },
    ],
  },
  {
    title: "Bông cải xanh xào ức gà",
    category: "Món xào",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 12,
    servings: 2,
    calories: 280,
    rating: 4.7,
    matchPercent: 92,
    source: "ai",
    story: "Thực đơn eat-clean giàu đạm, giữ trọn độ xanh giòn của bông cải.",
    aiTip: "Ướp ức gà với 1 muỗng cà phê dầu ô liu giúp thịt mềm ẩm không bị khô.",
    tags: ["eat clean", "ức gà", "gym"],
    ingredients: [
      { name: "Ức gà phi lê", amount: "250", unit: "g" },
      { name: "Bông cải xanh", amount: "250", unit: "g" },
      { name: "Tỏi băm", amount: "1", unit: "muỗng cà phê" },
      { name: "Dầu hào ít muối", amount: "1", unit: "muỗng canh" },
    ],
  },
  {
    title: "Đậu que xào tỏi tôm khô",
    category: "Món xào",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 10,
    servings: 3,
    calories: 185,
    rating: 4.6,
    matchPercent: 91,
    source: "user",
    story: "Vị ngọt mặn tự nhiên từ tôm khô làm đĩa đậu que xào thêm tròn vị.",
    aiTip: "Ngâm tôm khô nước ấm 10 phút rồi giữ lại chút nước ngâm để xào cùng đậu.",
    tags: ["món xào", "tôm khô", "gia đình"],
    ingredients: [
      { name: "Đậu cô ve", amount: "300", unit: "g" },
      { name: "Tôm khô", amount: "35", unit: "g" },
      { name: "Tỏi băm", amount: "1", unit: "muỗng canh" },
      { name: "Nước mắm", amount: "0.5", unit: "muỗng canh" },
    ],
  },

  // --- Món chay (10) ---
  {
    title: "Đậu hũ kho nấm rơm tiêu xanh",
    category: "Món chay",
    difficulty: "Dễ",
    prepMinutes: 12,
    cookMinutes: 20,
    servings: 3,
    calories: 210,
    rating: 4.8,
    matchPercent: 95,
    source: "user",
    story: "Đậu hũ vàng giòn kho cùng nấm rơm ngọt thanh và tiêu xanh thơm nồng cho bữa cơm chay đậm đà.",
    aiTip: "Chiên sơ đậu hũ vàng nhẹ các mặt để khi kho không bị nát và thấm gia vị hơn.",
    tags: ["món chay", "nấm rơm", "cơm nhà"],
    ingredients: [
      { name: "Đậu hũ trắng", amount: "3", unit: "bìa" },
      { name: "Nấm rơm", amount: "200", unit: "g" },
      { name: "Tiêu xanh", amount: "2", unit: "nhánh" },
      { name: "Nước tương", amount: "2", unit: "muỗng canh" },
      { name: "Hành boa rô", amount: "1", unit: "nhánh" },
    ],
  },
  {
    title: "Nấm đùi gà kho sả ớt chay",
    category: "Món chay",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 18,
    servings: 3,
    calories: 180,
    rating: 4.9,
    matchPercent: 93,
    source: "ai",
    story: "Nấm đùi gà dai giòn cắt khoanh, thấm sốt sả ớt cay nhẹ rất đưa cơm ngày rằm.",
    aiTip: "Khứa caro nhẹ lên mặt nấm để gia vị ngấm sâu khi kho lửa nhỏ.",
    tags: ["món chay", "nấm đùi gà", "sả ớt"],
    ingredients: [
      { name: "Nấm đùi gà", amount: "300", unit: "g" },
      { name: "Sả băm", amount: "2", unit: "muỗng canh" },
      { name: "Ớt băm", amount: "0.5", unit: "muỗng cà phê" },
      { name: "Nước tương", amount: "2", unit: "muỗng canh" },
      { name: "Đường nâu", amount: "1", unit: "muỗng canh" },
    ],
  },
  {
    title: "Cà tím nướng mỡ hành chay",
    category: "Món chay",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 20,
    servings: 3,
    calories: 165,
    rating: 4.7,
    matchPercent: 92,
    source: "user",
    story: "Cà tím mềm ngọt thơm khói nhẹ, rưới sốt nước tương boa rô và đậu phộng rang giòn.",
    aiTip: "Quét một lớp dầu mỏng lên cà tím trước khi nướng để vỏ mềm và không bị khô.",
    tags: ["món chay", "cà tím", "healthy"],
    ingredients: [
      { name: "Cà tím dài", amount: "2", unit: "quả" },
      { name: "Hành boa rô phi dầu", amount: "2", unit: "muỗng canh" },
      { name: "Đậu phộng rang giã dập", amount: "2", unit: "muỗng canh" },
      { name: "Nước tương", amount: "1.5", unit: "muỗng canh" },
    ],
  },
  {
    title: "Gỏi ngó sen chay đậu hũ",
    category: "Món chay",
    difficulty: "Trung bình",
    prepMinutes: 20,
    cookMinutes: 5,
    servings: 4,
    calories: 190,
    rating: 4.8,
    matchPercent: 89,
    source: "user",
    story: "Ngó sen giòn sần sật trộn cùng cà rốt, tàu hũ ky và rau răm với nước mắm chay chua ngọt.",
    aiTip: "Ngâm ngó sen với nước cốt chanh để giữ màu trắng đẹp và độ giòn.",
    tags: ["món chay", "gỏi", "thanh mát"],
    ingredients: [
      { name: "Ngó sen tươi", amount: "250", unit: "g" },
      { name: "Cà rốt bào sợi", amount: "100", unit: "g" },
      { name: "Đậu hũ chiên thái sợi", amount: "1", unit: "bìa" },
      { name: "Rau răm & đậu phộng", amount: "50", unit: "g" },
    ],
  },
  {
    title: "Đậu hũ sốt cà chua nấm hương chay",
    category: "Món chay",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 15,
    servings: 3,
    calories: 205,
    rating: 4.6,
    matchPercent: 98,
    source: "ai",
    story: "Món chay quốc dân siêu nhanh, cà chua sánh đỏ quyện đậu hũ béo mềm và nấm hương thơm.",
    aiTip: "Dùng nước ngâm nấm hương đã lọc cặn để om sốt giúp món ăn ngọt thanh tự nhiên.",
    tags: ["món chay", "đậu hũ", "tiết kiệm"],
    ingredients: [
      { name: "Đậu hũ trắng", amount: "3", unit: "bìa" },
      { name: "Cà chua chín", amount: "3", unit: "quả" },
      { name: "Nấm hương", amount: "5", unit: "tai" },
      { name: "Nước tương", amount: "1", unit: "muỗng canh" },
    ],
  },
  {
    title: "Bún xào chay thập cẩm",
    category: "Món chay",
    difficulty: "Dễ",
    prepMinutes: 15,
    cookMinutes: 12,
    servings: 3,
    calories: 320,
    rating: 4.7,
    matchPercent: 91,
    source: "user",
    story: "Đĩa bún xào nghệ vàng óng với đậu hũ, cà rốt, nấm mèo và giá hẹ giòn ngọt.",
    aiTip: "Xào riêng từng loại rau củ lửa lớn để giữ độ giòn và không bị ra nước.",
    tags: ["món chay", "bún xào", "đổi vị"],
    ingredients: [
      { name: "Bún tươi hoặc bún khô", amount: "300", unit: "g" },
      { name: "Đậu hũ chiên", amount: "1", unit: "bìa" },
      { name: "Cà rốt & nấm mèo", amount: "120", unit: "g" },
      { name: "Nước tương", amount: "2", unit: "muỗng canh" },
    ],
  },
  {
    title: "Cà ri rau củ nước cốt dừa chay",
    category: "Món chay",
    difficulty: "Trung bình",
    prepMinutes: 20,
    cookMinutes: 30,
    servings: 4,
    calories: 350,
    rating: 4.9,
    matchPercent: 88,
    source: "user",
    story: "Nồi cà ri chay béo thơm khoai lang, khoai môn và đậu hũ ăn kèm bánh mì cực cuốn.",
    aiTip: "Áp chảo sơ khoai trước khi nấu để miếng khoai bùi dẻo không bị bở nát.",
    tags: ["món chay", "cà ri", "cuối tuần"],
    ingredients: [
      { name: "Khoai lang vàng", amount: "250", unit: "g" },
      { name: "Cà rốt", amount: "1", unit: "củ" },
      { name: "Đậu hũ chiên", amount: "2", unit: "bìa" },
      { name: "Nước cốt dừa", amount: "250", unit: "ml" },
      { name: "Bột cà ri chay", amount: "1.5", unit: "muỗng canh" },
    ],
  },
  {
    title: "Cơm chiên hạt sen rau củ chay",
    category: "Món chay",
    difficulty: "Dễ",
    prepMinutes: 12,
    cookMinutes: 12,
    servings: 3,
    calories: 340,
    rating: 4.8,
    matchPercent: 90,
    source: "ai",
    story: "Hạt cơm tơi vàng thơm bùi hạt sen, đậu Hà Lan và cà rốt đầy đủ dưỡng chất.",
    aiTip: "Luộc chín mềm hạt sen trước rồi để thật ráo nước mới cho vào chiên cùng cơm.",
    tags: ["món chay", "cơm chiên", "healthy"],
    ingredients: [
      { name: "Cơm nguội", amount: "3", unit: "chén" },
      { name: "Hạt sen tươi", amount: "100", unit: "g" },
      { name: "Cà rốt & đậu Hà Lan", amount: "120", unit: "g" },
      { name: "Nước tương", amount: "1.5", unit: "muỗng canh" },
    ],
  },
  {
    title: "Chả giò chay khoai môn nấm mèo",
    category: "Món chay",
    difficulty: "Trung bình",
    prepMinutes: 25,
    cookMinutes: 15,
    servings: 4,
    calories: 310,
    rating: 4.8,
    matchPercent: 86,
    source: "user",
    story: "Cuốn chả giò vàng ruộm giòn rụm với nhân khoai môn bùi, nấm mèo giòn và miến dong.",
    aiTip: "Để ráo hoàn toàn phần nhân trước khi cuốn để vỏ bánh giữ giòn lâu sau khi chiên.",
    tags: ["món chay", "chả giò", "giòn rụm"],
    ingredients: [
      { name: "Bánh tráng rế", amount: "1", unit: "xấp" },
      { name: "Khoai môn bào sợi", amount: "200", unit: "g" },
      { name: "Nấm mèo & miến dong", amount: "80", unit: "g" },
      { name: "Cà rốt bào sợi", amount: "80", unit: "g" },
    ],
  },
  {
    title: "Khổ qua kho chay nấm đông cô",
    category: "Món chay",
    difficulty: "Dễ",
    prepMinutes: 12,
    cookMinutes: 25,
    servings: 3,
    calories: 175,
    rating: 4.6,
    matchPercent: 92,
    source: "ai",
    story: "Khổ qua chín mềm dịu vị đắng, thấm quyện nấm đông cô và nước tương đậm đà.",
    aiTip: "Chần sơ khổ qua 1 phút qua nước sôi có chút muối giúp giữ màu xanh và giảm đắng.",
    tags: ["món chay", "thanh đạm", "cơm nhà"],
    ingredients: [
      { name: "Khổ qua", amount: "2", unit: "quả" },
      { name: "Nấm đông cô tươi", amount: "150", unit: "g" },
      { name: "Đậu hũ chiên", amount: "1", unit: "bìa" },
      { name: "Nước tương", amount: "2", unit: "muỗng canh" },
    ],
  },

  // --- Món tráng miệng (10) ---
  {
    title: "Chè bưởi cốm dẻo thơm",
    category: "Món tráng miệng",
    difficulty: "Khó",
    prepMinutes: 30,
    cookMinutes: 35,
    servings: 5,
    calories: 290,
    rating: 4.8,
    matchPercent: 84,
    source: "user",
    story: "Cùi bưởi giòn không đắng kết hợp đậu xanh bùi và nước cốt dừa béo mịn.",
    aiTip: "Bóp xả cùi bưởi nhiều lần với muối rồi chần sôi để khử hết vị the đắng.",
    tags: ["tráng miệng", "chè", "ngọt mát"],
    ingredients: [
      { name: "Cùi bưởi", amount: "250", unit: "g" },
      { name: "Đậu xanh cà vỏ", amount: "150", unit: "g" },
      { name: "Bột năng", amount: "100", unit: "g" },
      { name: "Nước cốt dừa", amount: "200", unit: "ml" },
    ],
  },
  {
    title: "Bánh flan caramel sữa tươi",
    category: "Món tráng miệng",
    difficulty: "Trung bình",
    prepMinutes: 15,
    cookMinutes: 30,
    servings: 6,
    calories: 220,
    rating: 4.9,
    matchPercent: 96,
    source: "user",
    story: "Bánh flan mịn màng không rỗ mặt, thơm trứng sữa hòa quyện caramel đắng nhẹ.",
    aiTip: "Lọc hỗn hợp trứng sữa qua rây 2 lần và hấp lửa thật nhỏ để bánh láng mịn.",
    tags: ["tráng miệng", "bánh flan", "mát lạnh"],
    ingredients: [
      { name: "Trứng gà", amount: "4", unit: "quả" },
      { name: "Sữa tươi không đường", amount: "350", unit: "ml" },
      { name: "Sữa đặc", amount: "100", unit: "g" },
      { name: "Đường thắng caramel", amount: "60", unit: "g" },
    ],
  },
  {
    title: "Sữa chua trái cây granola",
    category: "Món tráng miệng",
    difficulty: "Dễ",
    prepMinutes: 5,
    cookMinutes: 0,
    servings: 2,
    calories: 210,
    rating: 4.8,
    matchPercent: 97,
    source: "ai",
    story: "Món tráng miệng mát lạnh, ít đường, tốt cho tiêu hóa sau bữa ăn chính.",
    aiTip: "Chỉ rắc granola ngay trước khi ăn để giữ độ giòn bùi của hạt.",
    tags: ["tráng miệng", "healthy", "không nấu"],
    ingredients: [
      { name: "Sữa chua Hy Lạp", amount: "2", unit: "hũ" },
      { name: "Dâu tây & xoài chín", amount: "120", unit: "g" },
      { name: "Granola", amount: "40", unit: "g" },
      { name: "Mật ong", amount: "1", unit: "muỗng cà phê" },
    ],
  },
  {
    title: "Chè hạt sen long nhãn thanh mát",
    category: "Món tráng miệng",
    difficulty: "Trung bình",
    prepMinutes: 20,
    cookMinutes: 30,
    servings: 4,
    calories: 195,
    rating: 4.9,
    matchPercent: 86,
    source: "user",
    story: "Vị ngọt thanh từ đường phèn, hạt sen bùi mềm lồng trong cùi nhãn giòn mát.",
    aiTip: "Dùng đường phèn thay đường cát trắng để nước chè ngọt dịu và trong hơn.",
    tags: ["tráng miệng", "chè", "giải nhiệt"],
    ingredients: [
      { name: "Hạt sen tươi", amount: "200", unit: "g" },
      { name: "Nhãn lồng tươi", amount: "300", unit: "g" },
      { name: "Đường phèn", amount: "100", unit: "g" },
      { name: "Lá dứa", amount: "2", unit: "lá" },
    ],
  },
  {
    title: "Tàu hũ nước đường gừng nóng",
    category: "Món tráng miệng",
    difficulty: "Trung bình",
    prepMinutes: 15,
    cookMinutes: 20,
    servings: 4,
    calories: 185,
    rating: 4.7,
    matchPercent: 89,
    source: "user",
    story: "Tàu hũ mềm tan như lụa chan nước đường gừng ấm nồng rất hợp tối se lạnh.",
    aiTip: "Thái gừng sợi mỏng nấu cùng đường thốt nốt lửa nhỏ để dậy hương thơm.",
    tags: ["tráng miệng", "tàu hũ", "truyền thống"],
    ingredients: [
      { name: "Sữa đậu nành nguyên chất", amount: "600", unit: "ml" },
      { name: "Gelatin lá hoặc bột", amount: "8", unit: "g" },
      { name: "Đường thốt nốt", amount: "120", unit: "g" },
      { name: "Gừng tươi", amount: "20", unit: "g" },
    ],
  },
  {
    title: "Panna cotta xoài tươi",
    category: "Món tráng miệng",
    difficulty: "Dễ",
    prepMinutes: 12,
    cookMinutes: 8,
    servings: 4,
    calories: 240,
    rating: 4.8,
    matchPercent: 90,
    source: "ai",
    story: "Lớp kem sữa béo nhẹ mềm mịn phủ sốt xoài chín vàng chua ngọt tươi mát.",
    aiTip: "Chỉ đun ấm kem sữa khoảng 60°C để hòa tan gelatin, không đun sôi.",
    tags: ["tráng miệng", "xoài", "mát lạnh"],
    ingredients: [
      { name: "Whipping cream", amount: "200", unit: "ml" },
      { name: "Sữa tươi", amount: "150", unit: "ml" },
      { name: "Xoài chín", amount: "1", unit: "quả" },
      { name: "Gelatin", amount: "6", unit: "g" },
    ],
  },
  {
    title: "Chè trôi nước gừng vừng",
    category: "Món tráng miệng",
    difficulty: "Trung bình",
    prepMinutes: 25,
    cookMinutes: 25,
    servings: 5,
    calories: 310,
    rating: 4.7,
    matchPercent: 85,
    source: "user",
    story: "Viên bánh nếp dẻo mềm bọc nhân đậu xanh bùi thơm trong nước đường gừng ấm áp.",
    aiTip: "Nhào bột nếp với nước ấm từng chút một để vỏ bánh dẻo mịn không bị nứt.",
    tags: ["tráng miệng", "chè", "ấm bụng"],
    ingredients: [
      { name: "Bột nếp", amount: "250", unit: "g" },
      { name: "Đậu xanh cà vỏ", amount: "150", unit: "g" },
      { name: "Đường thốt nốt", amount: "150", unit: "g" },
      { name: "Gừng & mè trắng", amount: "30", unit: "g" },
    ],
  },
  {
    title: "Rau câu dừa cà phê hai lớp",
    category: "Món tráng miệng",
    difficulty: "Dễ",
    prepMinutes: 10,
    cookMinutes: 15,
    servings: 6,
    calories: 140,
    rating: 4.8,
    matchPercent: 93,
    source: "ai",
    story: "Miếng rau câu giòn mát hai tầng hòa quyện vị cà phê thơm và cốt dừa béo.",
    aiTip: "Rót lớp thứ hai khi lớp thứ nhất vừa se mặt để hai lớp dính chặt không bị tách.",
    tags: ["tráng miệng", "rau câu", "giải nhiệt"],
    ingredients: [
      { name: "Bột rau câu giòn", amount: "10", unit: "g" },
      { name: "Cà phê pha sẵn", amount: "150", unit: "ml" },
      { name: "Nước cốt dừa", amount: "200", unit: "ml" },
      { name: "Đường cát", amount: "120", unit: "g" },
    ],
  },
  {
    title: "Chuối nướng nước cốt dừa",
    category: "Món tráng miệng",
    difficulty: "Dễ",
    prepMinutes: 15,
    cookMinutes: 25,
    servings: 4,
    calories: 270,
    rating: 4.8,
    matchPercent: 92,
    source: "user",
    story: "Chuối xiêm nướng thơm ngọt quyện nước cốt dừa sánh béo và đậu phộng rang giòn.",
    aiTip: "Bọc chuối với lớp nếp mỏng rồi nướng bằng nồi chiên không dầu để vỏ vàng đều.",
    tags: ["tráng miệng", "miền Tây", "chuối"],
    ingredients: [
      { name: "Chuối xiêm chín", amount: "4", unit: "quả" },
      { name: "Nước cốt dừa", amount: "200", unit: "ml" },
      { name: "Bột năng", amount: "1", unit: "muỗng canh" },
      { name: "Đậu phộng rang", amount: "30", unit: "g" },
    ],
  },
  {
    title: "Kem chuối đậu phộng sữa dừa",
    category: "Món tráng miệng",
    difficulty: "Dễ",
    prepMinutes: 15,
    cookMinutes: 0,
    servings: 6,
    calories: 190,
    rating: 4.7,
    matchPercent: 95,
    source: "ai",
    story: "Món kem tuổi thơ mát lạnh, bùi béo cốt dừa, dừa nạo và đậu phộng rang.",
    aiTip: "Ép chuối dẹp vừa phải để khi đông đá vẫn dễ cắn và thấm đều nước cốt dừa.",
    tags: ["tráng miệng", "mát lạnh", "không nấu"],
    ingredients: [
      { name: "Chuối xiêm chín", amount: "6", unit: "quả" },
      { name: "Nước cốt dừa", amount: "200", unit: "ml" },
      { name: "Dừa nạo sợi", amount: "60", unit: "g" },
      { name: "Đậu phộng rang giã dập", amount: "50", unit: "g" },
    ],
  },
];

const HASHTAGS_BY_CATEGORY = {
  "Món mặn": "#ComNhaNgon",
  "Món chay": "#MonChayThanhDam",
  "Món xào": "#MonXao15Phut",
  "Món canh": "#CanhNongMoiNgay",
  "Món tráng miệng": "#TrangMiengNgon",
};

const CAPTION_TEMPLATES = [
  (title) => `Hôm nay thử làm ${title} theo công thức tự lưu, cả nhà ăn sạch nồi cơm luôn!`,
  (title) => `Lần đầu nấu ${title} mà ngon bất ngờ, nước sốt vừa miệng cực kỳ.`,
  (title) => `Mở tủ lạnh quét bằng AI ra ngay gợi ý ${title}, tiết kiệm được bao nhiêu thời gian.`,
  (title) => `Cuối tuần rảnh tay vào bếp làm ${title}, thành phẩm thơm phức cả căn bếp.`,
  (title) => `Phiên bản ${title} ít dầu mỡ hơn một chút nhưng vẫn giữ trọn vị ngon nhà làm.`,
];

const COMMENT_POOL = [
  "Nhìn hấp dẫn quá, tối nay mình làm theo ngay!",
  "Cảm ơn bạn đã chia sẻ mẹo hay, rất dễ áp dụng.",
  "Màu món ăn đẹp quá, chắc chắn cực kỳ tốn cơm.",
  "Mình cũng mới nấu món này hôm qua, thêm chút tiêu nữa là chuẩn bài.",
  "Công thức rõ ràng quá, người mới tập nấu làm cũng ổn.",
  "Lưu lại ngay để cuối tuần đổi món cho cả nhà.",
  "Nhìn thành phẩm xịn như ngoài hàng luôn bạn ơi!",
  "Mình giảm bớt chút đường theo khẩu vị nhà vẫn rất ngon.",
  "Đúng món tủ lạnh nhà mình đang đủ nguyên liệu luôn!",
  "Xin thêm bí quyết căn lửa để món này không bị khô với ạ.",
];

const REPORT_SPECS = [
  { postIndex: 3, reporterIdx: 5, reason: "spam", details: "Caption lặp lại nội dung quảng cáo.", status: "pending" },
  { postIndex: 11, reporterIdx: 2, reason: "misinformation", details: "Thời gian nấu ghi hơi ngắn so với thực tế.", status: "pending" },
  { postIndex: 22, reporterIdx: 7, reason: "inappropriate", details: "Ngôn từ bình luận chưa phù hợp cộng đồng.", status: "pending" },
  { postIndex: 34, reporterIdx: 0, reason: "spam", details: "Nghi ngờ đăng trùng bài cũ.", status: "pending" },
  { postIndex: 18, reporterIdx: 4, reason: "other", details: "Đã chỉnh sửa lại tiêu đề cho rõ hơn.", status: "resolved" },
  { postIndex: 41, reporterIdx: 8, reason: "misinformation", details: "Kiểm tra lại thấy công thức hoàn toàn bình thường.", status: "dismissed" },
];

function pad2(n) {
  return String(n).padStart(2, "0");
}

function buildSteps(title) {
  return [
    {
      stepNumber: 1,
      title: "Sơ chế nguyên liệu",
      instruction: `Rửa sạch, để ráo và cắt thái các nguyên liệu chính cho món ${title} thành miếng vừa ăn.`,
      durationSeconds: 300,
      heatLevel: "Không dùng lửa",
      tip: "Chuẩn bị sẵn gia vị ra chén nhỏ giúp nấu nhanh và đều tay hơn.",
    },
    {
      stepNumber: 2,
      title: "Phi thơm và chế biến chính",
      instruction: `Làm nóng chảo/nồi với lửa vừa, phi thơm hành tỏi rồi cho nguyên liệu chính vào đảo đều tay.`,
      durationSeconds: 420,
      heatLevel: "Lửa vừa",
      tip: "Canh lửa ổn định để nguyên liệu chín tới, không bị cháy xém.",
    },
    {
      stepNumber: 3,
      title: "Nêm nếm và hoàn thiện",
      instruction: "Nêm gia vị vừa khẩu vị gia đình, thêm rau thơm nếu có rồi tắt bếp và trình bày ra đĩa.",
      durationSeconds: 180,
      heatLevel: "Lửa nhỏ",
      tip: "Nếm lại trước khi tắt bếp để vị mặn ngọt hài hòa.",
    },
  ];
}

function buildDataset(nowMs = Date.now()) {
  const dayMs = 24 * 60 * 60 * 1000;
  const hourMs = 60 * 60 * 1000;

  const usersDocs = [];
  const publicProfilesDocs = [];
  const recipesUserDocs = [];
  const publicRecipesDocs = [];
  const ratingDocs = [];
  const postDocs = [];
  const commentDocs = [];
  const reportDocs = [];

  for (let i = 0; i < USERS.length; i += 1) {
    const u = USERS[i];
    const createdAt = new Date(nowMs - (14 - i) * dayMs);
    const updatedAt = new Date(nowMs - (i % 5) * dayMs - (i + 1) * hourMs);
    usersDocs.push({
      id: u.uid,
      data: {
        userId: u.uid,
        displayName: u.displayName,
        bio: u.bio,
        avatarUrl: "",
        levelTitle: u.levelTitle,
        recipesCount: 5,
        cooksnapsCount: 5,
        savedCount: u.savedCount,
        aiScansCount: u.aiScansCount,
        createdAt,
        updatedAt,
      },
    });
    publicProfilesDocs.push({
      id: u.uid,
      data: {
        userId: u.uid,
        displayName: u.displayName,
        bio: u.bio,
        avatarUrl: "",
        updatedAt,
      },
    });
  }

  // Distribute 50 recipes evenly: user i gets recipes i, i+10, i+20, i+30, i+40 (1 from each category!)
  for (let rIdx = 0; rIdx < RECIPE_CATALOG.length; rIdx += 1) {
    const tpl = RECIPE_CATALOG[rIdx];
    const ownerIdx = rIdx % USERS.length;
    const owner = USERS[ownerIdx];
    const originalRecipeId = `seed_recipe_${pad2(rIdx + 1)}`;
    const publicId = `${owner.uid}_${originalRecipeId}`;
    // Spread timestamps across the last 7 days for Dashboard growth chart
    const daysAgo = rIdx % 7;
    const hoursAgo = (rIdx * 3) % 18;
    const createdAt = new Date(nowMs - daysAgo * dayMs - hoursAgo * hourMs);
    const updatedAt = new Date(Math.min(nowMs - 60_000, createdAt.getTime() + 15 * 60_000));

    const ratingCount = 4 + ((rIdx * 3) % 17); // 4..20 ratings
    const ratingSum = Math.min(
      ratingCount * 5,
      Math.max(ratingCount, Math.round(tpl.rating * ratingCount))
    );
    const actualAvg = Math.round((ratingSum / ratingCount) * 10) / 10;

    const baseRecipe = {
      userId: owner.uid,
      title: tpl.title,
      story: tpl.story,
      category: tpl.category,
      difficulty: tpl.difficulty,
      prepMinutes: tpl.prepMinutes,
      cookMinutes: tpl.cookMinutes,
      servings: tpl.servings,
      calories: tpl.calories,
      rating: actualAvg,
      matchPercent: tpl.matchPercent,
      imageKey: "",
      authorName: owner.displayName,
      aiTip: tpl.aiTip,
      source: tpl.source,
      visibility: "public",
      originalRecipeId,
      favorite: false,
      collectionId: "",
      ingredients: tpl.ingredients,
      steps: buildSteps(tpl.title),
      tags: tpl.tags,
      createdAt,
      updatedAt,
    };

    publicRecipesDocs.push({ id: publicId, data: baseRecipe });
    recipesUserDocs.push({ uid: owner.uid, id: originalRecipeId, data: baseRecipe });
    ratingDocs.push({
      id: publicId,
      data: {
        ownerId: owner.uid,
        recipeId: originalRecipeId,
        catalog: false,
        sum: ratingSum,
        count: ratingCount,
        updatedAt,
      },
    });

    // Corresponding Cooksnap post (50 total, 5 per user)
    const postId = `seed_post_${pad2(rIdx + 1)}`;
    const postDaysAgo = (rIdx + 2) % 7;
    const postHoursAgo = (rIdx * 2 + 1) % 18;
    const postCreatedAt = new Date(nowMs - postDaysAgo * dayMs - postHoursAgo * hourMs);
    const postUpdatedAt = new Date(Math.min(nowMs - 30_000, postCreatedAt.getTime() + 10 * 60_000));
    const caption = CAPTION_TEMPLATES[rIdx % CAPTION_TEMPLATES.length](tpl.title);
    const likesCount = 8 + ((rIdx * 13 + 7) % 138); // 8..145

    postDocs.push({
      id: postId,
      data: {
        userId: owner.uid,
        authorName: owner.displayName,
        authorBadge: owner.badge,
        authorAvatarUrl: "",
        caption,
        hashtag: HASHTAGS_BY_CATEGORY[tpl.category] ?? "#BepAI",
        recipeTitle: tpl.title,
        recipeId: publicId,
        imageKey: "",
        likesCount,
        commentsCount: 2,
        createdAt: postCreatedAt,
        updatedAt: postUpdatedAt,
      },
    });

    // 2 realistic comments per post from other users (100 comments total)
    for (let c = 0; c < 2; c += 1) {
      const commenter = USERS[(ownerIdx + c + 1) % USERS.length];
      const commentId = `seed_comment_${pad2(rIdx + 1)}_${c + 1}`;
      commentDocs.push({
        postId,
        id: commentId,
        data: {
          userId: commenter.uid,
          authorName: commenter.displayName,
          text: COMMENT_POOL[(rIdx + c * 3) % COMMENT_POOL.length],
          createdAt: new Date(
            Math.min(nowMs - 15_000, postCreatedAt.getTime() + (c + 1) * 20 * 60_000)
          ),
        },
      });
    }
  }

  // 6 community reports (4 pending, 1 resolved, 1 dismissed)
  for (const spec of REPORT_SPECS) {
    const post = postDocs[spec.postIndex];
    const reporter = USERS[spec.reporterIdx];
    const safeReporter =
      reporter.uid === post.data.userId
        ? USERS[(spec.reporterIdx + 1) % USERS.length]
        : reporter;
    const reportId = `${safeReporter.uid}_${post.id}`;
    reportDocs.push({
      id: reportId,
      data: {
        userId: safeReporter.uid,
        postId: post.id,
        postOwnerId: post.data.userId,
        reason: spec.reason,
        details: spec.details,
        status: spec.status,
        captionSnapshot: post.data.caption,
        imageSnapshot: "",
        createdAt: new Date(Math.min(nowMs - 10_000, post.data.createdAt.getTime() + 45 * 60_000)),
      },
    });
  }

  const RECIPE_REPORT_SPECS = [
    { recipeIndex: 2, reporterIdx: 6, reason: "misinformation", details: "Định lượng gia vị hơi mặn so với 3 phần ăn.", status: "pending" },
    { recipeIndex: 14, reporterIdx: 1, reason: "spam", details: "Nội dung trùng lặp với công thức cũ.", status: "pending" },
    { recipeIndex: 29, reporterIdx: 5, reason: "inappropriate", details: "Tiêu đề món ghi chưa phù hợp.", status: "pending" },
    { recipeIndex: 43, reporterIdx: 3, reason: "other", details: "Đã kiểm tra và xác nhận hợp lệ.", status: "resolved" },
  ];
  const recipeReportDocs = [];
  for (const spec of RECIPE_REPORT_SPECS) {
    const recipe = publicRecipesDocs[spec.recipeIndex];
    const reporter = USERS[spec.reporterIdx];
    const safeReporter =
      reporter.uid === recipe.data.userId
        ? USERS[(spec.reporterIdx + 1) % USERS.length]
        : reporter;
    const reportId = `${safeReporter.uid}_${recipe.id}`;
    recipeReportDocs.push({
      id: reportId,
      data: {
        userId: safeReporter.uid,
        recipeId: recipe.id,
        recipeOwnerId: recipe.data.userId,
        reason: spec.reason,
        details: spec.details,
        status: spec.status,
        titleSnapshot: recipe.data.title,
        imageSnapshot: "",
        createdAt: new Date(Math.min(nowMs - 10_000, recipe.data.createdAt.getTime() + 60 * 60_000)),
      },
    });
  }

  return {
    usersDocs,
    publicProfilesDocs,
    recipesUserDocs,
    publicRecipesDocs,
    ratingDocs,
    postDocs,
    commentDocs,
    reportDocs,
    recipeReportDocs,
  };
}

function validateDataset(ds, nowMs) {
  const errors = [];
  const validIdRe = /^[a-zA-Z0-9_-]{1,128}$/;
  const checkTs = (label, d) => {
    if (!(d instanceof Date) || Number.isNaN(d.getTime()) || d.getTime() > nowMs) {
      errors.push(`${label}: invalid timestamp`);
    }
  };

  for (const u of ds.usersDocs) {
    if (!validIdRe.test(u.id)) errors.push(`users/${u.id}: invalid id`);
    if (u.data.displayName.length < 1 || u.data.displayName.length > 60) {
      errors.push(`users/${u.id}: invalid displayName length`);
    }
    checkTs(`users/${u.id}.createdAt`, u.data.createdAt);
    checkTs(`users/${u.id}.updatedAt`, u.data.updatedAt);
  }

  for (const r of ds.publicRecipesDocs) {
    if (!validIdRe.test(r.id)) errors.push(`public_recipes/${r.id}: invalid id`);
    if (!["Dễ", "Trung bình", "Khó"].includes(r.data.difficulty)) {
      errors.push(`public_recipes/${r.id}: invalid difficulty`);
    }
    if (!["catalog", "ai", "user"].includes(r.data.source)) {
      errors.push(`public_recipes/${r.id}: invalid source`);
    }
    if (r.data.title.length < 1 || r.data.title.length > 120) {
      errors.push(`public_recipes/${r.id}: invalid title length`);
    }
    if (r.data.ingredients.length < 1 || r.data.ingredients.length > 40) {
      errors.push(`public_recipes/${r.id}: invalid ingredients length`);
    }
    if (r.data.steps.length < 1 || r.data.steps.length > 30) {
      errors.push(`public_recipes/${r.id}: invalid steps length`);
    }
    if (r.data.favorite !== false || r.data.visibility !== "public" || r.data.collectionId !== "") {
      errors.push(`public_recipes/${r.id}: public flags mismatch`);
    }
    checkTs(`public_recipes/${r.id}.createdAt`, r.data.createdAt);
    checkTs(`public_recipes/${r.id}.updatedAt`, r.data.updatedAt);
  }

  for (const rt of ds.ratingDocs) {
    if (rt.data.sum < rt.data.count || rt.data.sum > rt.data.count * 5) {
      errors.push(`recipe_ratings/${rt.id}: invalid sum/count bounds`);
    }
  }

  for (const p of ds.postDocs) {
    if (!validIdRe.test(p.id)) errors.push(`community_posts/${p.id}: invalid id`);
    if (p.data.caption.length < 1 || p.data.caption.length > 600) {
      errors.push(`community_posts/${p.id}: invalid caption length`);
    }
    checkTs(`community_posts/${p.id}.createdAt`, p.data.createdAt);
    checkTs(`community_posts/${p.id}.updatedAt`, p.data.updatedAt);
  }

  for (const c of ds.commentDocs) {
    if (c.data.text.length < 1 || c.data.text.length > 600) {
      errors.push(`comments/${c.id}: invalid text length`);
    }
    checkTs(`comments/${c.id}.createdAt`, c.data.createdAt);
  }

  for (const rep of ds.reportDocs) {
    if (!["spam", "inappropriate", "misinformation", "harassment", "other"].includes(rep.data.reason)) {
      errors.push(`reports/${rep.id}: invalid reason`);
    }
    if (!["pending", "resolved", "dismissed"].includes(rep.data.status)) {
      errors.push(`reports/${rep.id}: invalid status`);
    }
    if (rep.data.userId === rep.data.postOwnerId) {
      errors.push(`reports/${rep.id}: reporter cannot equal postOwnerId`);
    }
    checkTs(`reports/${rep.id}.createdAt`, rep.data.createdAt);
  }

  return errors;
}

function convertDatesToTimestamps(obj, Timestamp) {
  if (obj instanceof Date) return Timestamp.fromDate(obj);
  if (Array.isArray(obj)) return obj.map((item) => convertDatesToTimestamps(item, Timestamp));
  if (obj && typeof obj === "object") {
    const out = {};
    for (const [k, v] of Object.entries(obj)) {
      out[k] = convertDatesToTimestamps(v, Timestamp);
    }
    return out;
  }
  return obj;
}

async function commitOps(db, ops) {
  for (let i = 0; i < ops.length; i += MAX_BATCH_OPS) {
    const chunk = ops.slice(i, i + MAX_BATCH_OPS);
    const batch = db.batch();
    for (const op of chunk) {
      if (op.type === "set") batch.set(op.ref, op.data);
      else batch.delete(op.ref);
    }
    await batch.commit();
  }
}

async function main() {
  const nowMs = Date.now();
  const ds = buildDataset(nowMs);
  const errors = validateDataset(ds, nowMs);

  console.log("Dataset summary:");
  console.log(`- users / public_profiles : ${ds.usersDocs.length}`);
  console.log(`- public_recipes / user recipes : ${ds.publicRecipesDocs.length}`);
  console.log(`- recipe_ratings : ${ds.ratingDocs.length}`);
  console.log(`- community_posts : ${ds.postDocs.length}`);
  console.log(`- comments : ${ds.commentDocs.length}`);
  console.log(`- community_reports : ${ds.reportDocs.length}`);
  console.log(`- schema validation errors : ${errors.length}`);

  if (errors.length > 0) {
    console.error(errors.join("\n"));
    process.exit(1);
  }

  if (isDryRun) {
    console.log("Dry-run passed! No Firestore writes performed.");
    return;
  }

  const keyPath = keyPathArg || process.env.GOOGLE_APPLICATION_CREDENTIALS;
  if (!keyPath) {
    console.error(
      "Missing service account key. Pass --key <path.json> or set GOOGLE_APPLICATION_CREDENTIALS."
    );
    process.exit(1);
  }

  const resolvedKeyPath = path.resolve(keyPath);
  if (!fs.existsSync(resolvedKeyPath)) {
    console.error(`Service account key file not found: ${resolvedKeyPath}`);
    process.exit(1);
  }

  const { initializeApp, cert } = await import("firebase-admin/app");
  const { getFirestore, Timestamp } = await import("firebase-admin/firestore");

  const serviceAccount = JSON.parse(fs.readFileSync(resolvedKeyPath, "utf8"));
  const app = initializeApp({
    credential: cert(serviceAccount),
    projectId: PROJECT_ID,
  });
  const db = getFirestore(app, DATABASE_ID);

  const ops = [];
  if (isClean) {
    for (const rep of ds.recipeReportDocs) ops.push({ type: "delete", ref: db.collection("recipe_reports").doc(rep.id) });
    for (const rep of ds.reportDocs) ops.push({ type: "delete", ref: db.collection("community_reports").doc(rep.id) });
    for (const c of ds.commentDocs) ops.push({ type: "delete", ref: db.collection("community_posts").doc(c.postId).collection("comments").doc(c.id) });
    for (const p of ds.postDocs) ops.push({ type: "delete", ref: db.collection("community_posts").doc(p.id) });
    for (const rt of ds.ratingDocs) ops.push({ type: "delete", ref: db.collection("recipe_ratings").doc(rt.id) });
    for (const r of ds.publicRecipesDocs) ops.push({ type: "delete", ref: db.collection("public_recipes").doc(r.id) });
    for (const r of ds.recipesUserDocs) ops.push({ type: "delete", ref: db.collection("users").doc(r.uid).collection("recipes").doc(r.id) });
    for (const u of ds.publicProfilesDocs) ops.push({ type: "delete", ref: db.collection("public_profiles").doc(u.id) });
    for (const u of ds.usersDocs) ops.push({ type: "delete", ref: db.collection("users").doc(u.id) });
    await commitOps(db, ops);
    console.log(`Cleaned ${ops.length} seeded documents from ${DATABASE_ID}.`);
    return;
  }

  for (const u of ds.usersDocs) {
    ops.push({ type: "set", ref: db.collection("users").doc(u.id), data: convertDatesToTimestamps(u.data, Timestamp) });
  }
  for (const u of ds.publicProfilesDocs) {
    ops.push({ type: "set", ref: db.collection("public_profiles").doc(u.id), data: convertDatesToTimestamps(u.data, Timestamp) });
  }
  for (const r of ds.recipesUserDocs) {
    ops.push({ type: "set", ref: db.collection("users").doc(r.uid).collection("recipes").doc(r.id), data: convertDatesToTimestamps(r.data, Timestamp) });
  }
  for (const r of ds.publicRecipesDocs) {
    ops.push({ type: "set", ref: db.collection("public_recipes").doc(r.id), data: convertDatesToTimestamps(r.data, Timestamp) });
  }
  for (const rt of ds.ratingDocs) {
    ops.push({ type: "set", ref: db.collection("recipe_ratings").doc(rt.id), data: convertDatesToTimestamps(rt.data, Timestamp) });
  }
  for (const p of ds.postDocs) {
    ops.push({ type: "set", ref: db.collection("community_posts").doc(p.id), data: convertDatesToTimestamps(p.data, Timestamp) });
  }
  for (const c of ds.commentDocs) {
    ops.push({ type: "set", ref: db.collection("community_posts").doc(c.postId).collection("comments").doc(c.id), data: convertDatesToTimestamps(c.data, Timestamp) });
  }
  for (const rep of ds.reportDocs) {
    ops.push({ type: "set", ref: db.collection("community_reports").doc(rep.id), data: convertDatesToTimestamps(rep.data, Timestamp) });
  }
  for (const rep of ds.recipeReportDocs) {
    ops.push({ type: "set", ref: db.collection("recipe_reports").doc(rep.id), data: convertDatesToTimestamps(rep.data, Timestamp) });
  }

  await commitOps(db, ops);
  console.log(`Seeded ${ops.length} documents successfully into ${PROJECT_ID} / ${DATABASE_ID}.`);
}

main().catch((err) => {
  console.error("Seed failed:", err);
  process.exit(1);
});
