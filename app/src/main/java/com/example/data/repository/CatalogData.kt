package com.example.data.repository

import com.example.data.model.AppNotification
import com.example.data.model.CommunityPost
import com.example.data.model.PantryIngredient
import com.example.data.model.RecipeCollection
import com.example.data.model.RecipeIngredient
import com.example.data.model.RecipeStep
import com.example.data.model.UserRecipe

object CatalogData {

    val recipeCategories = listOf(
        "Món mặn",
        "Món chay",
        "Món xào",
        "Món canh",
        "Món tráng miệng"
    )

    val featuredCategories = listOf("Tất cả") + recipeCategories

    val quickScanIngredients = listOf(
        "Thịt ba chỉ",
        "Trứng gà",
        "Cà chua",
        "Cá lóc",
        "Cà rốt",
        "Bông cải xanh",
        "Đậu hũ",
        "Rau muống",
        "Thịt bò",
        "Tôm tươi"
    )

    val pantryStapleSpices = listOf(
        "Nước mắm",
        "Tỏi",
        "Hành tím",
        "Hành lá",
        "Tiêu xay",
        "Đường",
        "Dầu ăn",
        "Nước tương",
        "Gừng",
        "Ớt tươi"
    )

    val cookingStyleFilters = listOf(
        "Nhanh dưới 20p",
        "Cơm nhà đậm đà",
        "Ít dầu mỡ",
        "Tiết kiệm tối đa",
        "Thanh đạm giải nhiệt"
    )

    val catalogRecipes: List<UserRecipe> = listOf(
        UserRecipe(
            id = "catalog_thit_kho_tau",
            title = "Thịt Kho Tàu Trứng Cút Nước Dừa",
            story = "Món cơm gia đình trứ danh với thịt ba chỉ mềm rục, màu cánh gián óng ánh và vị béo thơm từ nước dừa tươi.",
            category = "Món mặn",
            difficulty = "Trung bình",
            prepMinutes = 15,
            cookMinutes = 40,
            servings = 4,
            calories = 520,
            rating = 0.0,
            matchPercent = 96,
            imageKey = "thit_kho_tau",
            authorName = "BếpAI",
            aiTip = "Thắng nước màu với lửa nhỏ cho tới khi chuyển cánh gián rồi mới đổ nước dừa để thịt lên màu bóng đẹp mà không bị đắng.",
            source = "catalog",
            favorite = false,
            ingredients = listOf(
                RecipeIngredient("Thịt ba chỉ", "500", "g", true),
                RecipeIngredient("Trứng cút luộc bóc vỏ", "15", "quả", true),
                RecipeIngredient("Nước dừa tươi", "400", "ml", false),
                RecipeIngredient("Nước mắm ngon", "3", "muỗng canh", true),
                RecipeIngredient("Hành tím & Tỏi băm", "2", "muỗng canh", true),
                RecipeIngredient("Đường thốt nốt", "2", "muỗng canh", true)
            ),
            steps = listOf(
                RecipeStep(1, "Sơ chế & ướp thịt", "Thái thịt ba chỉ thành miếng vuông khoảng 4cm, chần nhanh qua nước sôi 1 phút rồi rửa sạch. Ướp thịt với nước mắm, hành tỏi băm và tiêu trong 20 phút.", 300, "Không bật lửa", "Chần sơ giúp nước kho trong và thịt không bị hôi."),
                RecipeStep(2, "Thắng nước màu & áp chảo", "Đun nóng 2 muỗng đường với ít nước đến khi chuyển màu cánh gián, cho thịt vào đảo săn các mặt để giữ form.", 240, "Lửa vừa", "Không đảo đường quá tay khi đường chưa tan hết."),
                RecipeStep(3, "Kho liu riu với nước dừa", "Đổ nước dừa tươi ngập mặt thịt, hớt bọt khi sôi rồi hạ nhỏ lửa kho 25 phút. Cho trứng cút vào kho thêm 15 phút cho thấm vị.", 900, "Lửa nhỏ", "Mở hé vung giúp nước kho sánh nhẹ và thịt mềm mọng.")
            ),
            tags = listOf("Cơm nhà", "Món mặn", "Truyền thống")
        ),
        UserRecipe(
            id = "catalog_canh_chua",
            title = "Canh Chua Cá Lóc Miền Tây",
            story = "Tô canh thanh mát chuẩn vị Nam Bộ với vị chua dịu của me, thơm lừng ngò ôm, bạc hà và thịt cá lóc ngọt chắc.",
            category = "Món canh",
            difficulty = "Dễ",
            prepMinutes = 15,
            cookMinutes = 20,
            servings = 4,
            calories = 290,
            rating = 0.0,
            matchPercent = 92,
            imageKey = "canh_chua",
            authorName = "BếpAI",
            aiTip = "Phi thơm tỏi giã dập và rưới lên mặt nồi canh khi vừa tắt bếp sẽ giúp hương thơm dậy gấp đôi.",
            source = "catalog",
            favorite = true,
            ingredients = listOf(
                RecipeIngredient("Cá lóc đồng cắt lát", "500", "g", false),
                RecipeIngredient("Thơm (dứa) cắt lát", "150", "g", true),
                RecipeIngredient("Cà chua bổ múi cau", "2", "quả", true),
                RecipeIngredient("Me vắt lấy nước cốt", "40", "g", true),
                RecipeIngredient("Bạc hà, đậu bắp, giá đỗ", "300", "g", false),
                RecipeIngredient("Ngò ôm & rau quế", "1", "bó nhỏ", true)
            ),
            steps = listOf(
                RecipeStep(1, "Nấu nước dùng chua ngọt", "Đun sôi 1.2L nước với nước cốt me, thơm và cà chua. Nêm nước mắm, ít đường và muối cho vừa vị chua thanh.", 360, "Lửa lớn", "Cho thơm vào sớm giúp nước dùng ngọt tự nhiên."),
                RecipeStep(2, "Nấu cá lóc", "Thả nhẹ từng lát cá lóc vào nồi nước đang sôi, không khuấy mạnh tay để cá không bị nát, nấu khoảng 6 phút.", 360, "Lửa vừa", "Hớt sạch bọt để nước canh trong vắt."),
                RecipeStep(3, "Hoàn thiện rau thơm", "Cho đậu bắp, bạc hà vào nấu 2 phút, cuối cùng cho giá đỗ và rau thơm vào rồi tắt bếp ngay.", 180, "Lửa vừa", "Giữ giá đỗ giòn sần sật bằng cách cho sau cùng.")
            ),
            tags = listOf("Món canh", "Thanh mát", "Miền Tây")
        ),
        UserRecipe(
            id = "catalog_trung_ca_chua",
            title = "Trứng Bác Cà Chua Hành Lá 10 Phút",
            story = "Món cứu nguy bữa tối bận rộn: trứng mềm mịn béo ngậy hòa quyện sốt cà chua sánh đỏ, ăn kèm cơm trắng nóng hổi.",
            category = "Món mặn",
            difficulty = "Dễ",
            prepMinutes = 5,
            cookMinutes = 8,
            servings = 2,
            calories = 310,
            rating = 0.0,
            matchPercent = 100,
            imageKey = "trung_ca_chua",
            authorName = "BếpAI",
            aiTip = "Đánh trứng cùng 1 muỗng nước lọc hoặc sữa tươi không đường sẽ giúp trứng tơi xốp và không bị khô.",
            source = "catalog",
            favorite = true,
            ingredients = listOf(
                RecipeIngredient("Trứng gà ta", "4", "quả", true),
                RecipeIngredient("Cà chua chín mọng", "3", "quả", true),
                RecipeIngredient("Hành lá thái nhỏ", "2", "nhánh", true),
                RecipeIngredient("Nước mắm", "1", "muỗng cà phê", true),
                RecipeIngredient("Hành tím băm", "1", "củ", true)
            ),
            steps = listOf(
                RecipeStep(1, "Đánh trứng & xào cà chua", "Đánh tan trứng với chút nước mắm. Phi thơm hành tím, cho cà chua vào xào nhuyễn cùng chút nước cho ra sốt sánh.", 240, "Lửa vừa", "Cà chua chín mềm sẽ giúp sốt ngọt dịu không cần nhiều đường."),
                RecipeStep(2, "Đảo trứng tạo độ mềm", "Đổ trứng vào chảo sốt cà chua, đợi mặt dưới hơi se lại rồi đẩy nhẹ từ ngoài vào trong cho tới khi trứng vừa chín tới.", 180, "Lửa nhỏ", "Tắt bếp ngay khi trứng còn hơi ướt mặt."),
                RecipeStep(3, "Rắc hành lá & tiêu", "Rắc hành lá và tiêu xay lên trên, dùng nóng với cơm trắng.", 60, "Tắt bếp", "Có thể thêm ít dầu mè nếu thích hương thơm béo.")
            ),
            tags = listOf("Dưới 20 phút", "Tiết kiệm", "Bữa sáng")
        ),
        UserRecipe(
            id = "catalog_thit_xao_ca_rot",
            title = "Thịt Heo Xào Cà Rốt Bông Cải Xanh",
            story = "Đĩa xào đầy màu sắc, giòn ngọt tự nhiên và cân bằng dinh dưỡng cho cả gia đình chỉ trong 15 phút.",
            category = "Món xào",
            difficulty = "Dễ",
            prepMinutes = 7,
            cookMinutes = 8,
            servings = 3,
            calories = 360,
            rating = 0.0,
            matchPercent = 94,
            imageKey = "thit_xao_ca_rot",
            authorName = "BếpAI",
            aiTip = "Chần bông cải và cà rốt 40 giây rồi ngâm nước lạnh giúp rau giữ được màu xanh mướt và độ giòn khi xào.",
            source = "catalog",
            favorite = false,
            ingredients = listOf(
                RecipeIngredient("Thịt nạc vai thái mỏng", "300", "g", true),
                RecipeIngredient("Bông cải xanh", "250", "g", true),
                RecipeIngredient("Cà rốt tỉa lát", "1", "củ", true),
                RecipeIngredient("Dầu hào", "1.5", "muỗng canh", true),
                RecipeIngredient("Tỏi băm", "3", "tép", true)
            ),
            steps = listOf(
                RecipeStep(1, "Chần rau củ giữ màu", "Chần nhanh bông cải và cà rốt trong nước sôi có chút muối 45 giây rồi vớt ra tô nước đá.", 180, "Lửa lớn", "Bước này giúp rau chín đều mà không ra nước khi xào."),
                RecipeStep(2, "Xào săn thịt với tỏi", "Phi thơm tỏi băm, cho thịt đã ướp dầu hào vào xào nhanh trên lửa lớn 2 phút.", 120, "Lửa lớn", "Lửa lớn giữ thịt mềm ngọt bên trong."),
                RecipeStep(3, "Trộn đều rau củ & nêm vị", "Cho bông cải, cà rốt vào đảo chung 2 phút, nêm thêm chút dầu hào và rắc tiêu xay.", 120, "Lửa lớn", "Không xào quá lâu làm bông cải bị mềm nhũn.")
            ),
            tags = listOf("Món xào", "Healthy", "Dưới 20 phút")
        ),
        UserRecipe(
            id = "catalog_banh_xeo",
            title = "Bánh Xèo Giòn Rụm & Rau Muống Xào Tỏi",
            story = "Vỏ bánh vàng ươm giòn tan kết hợp nhân tôm thịt giá đỗ, ăn kèm đĩa rau muống xào tỏi xanh mướt.",
            category = "Món mặn",
            difficulty = "Trung bình",
            prepMinutes = 20,
            cookMinutes = 25,
            servings = 4,
            calories = 490,
            rating = 0.0,
            matchPercent = 85,
            imageKey = "banh_xeo_rau_muong",
            authorName = "BếpAI",
            aiTip = "Pha bột bánh xèo cùng nửa lon soda hoặc bia lạnh giúp vỏ bánh giòn rụm lâu hơn sau khi chiên.",
            source = "catalog",
            favorite = false,
            ingredients = listOf(
                RecipeIngredient("Bột bánh xèo pha sẵn", "250", "g", false),
                RecipeIngredient("Tôm tươi bóc vỏ", "200", "g", true),
                RecipeIngredient("Thịt ba chỉ thái mỏng", "200", "g", true),
                RecipeIngredient("Rau muống nhặt khúc", "1", "bó", true),
                RecipeIngredient("Giá đỗ & hành lá", "150", "g", true)
            ),
            steps = listOf(
                RecipeStep(1, "Pha bột nghỉ 20 phút", "Khuấy bột bánh xèo với nước cốt dừa, nghệ và hành lá, để bột nghỉ cho nở mịn.", 240, "Không bật lửa", "Để bột nghỉ giúp bánh không bị rách khi tráng."),
                RecipeStep(2, "Đổ bánh xèo giòn rụm", "Xào sơ tôm thịt trên chảo nóng, đổ một vá bột tráng mỏng quanh chảo, rắc giá đỗ rồi đậy vung 2 phút.", 300, "Lửa vừa", "Mở vung thêm 1 phút cuối để vỏ thoát hơi nước và giòn tan."),
                RecipeStep(3, "Xào rau muống tỏi", "Xào nhanh rau muống với tỏi đập dập trên lửa lớn trong 2 phút, nêm nước mắm vừa ăn.", 150, "Lửa lớn", "Dùng nhiều tỏi đập dập cho thơm dậy mùi.")
            ),
            tags = listOf("Cuối tuần", "Món mặn", "Truyền thống")
        ),
        UserRecipe(
            id = "catalog_ca_kho_to",
            title = "Mâm Cơm Cá Kho Tộ Đậm Đà",
            story = "Nồi cá kho tộ kẹo sệt thơm mùi tiêu xanh và nước màu, món ăn gắn kết mọi thành viên bên mâm cơm tối.",
            category = "Món mặn",
            difficulty = "Trung bình",
            prepMinutes = 15,
            cookMinutes = 30,
            servings = 4,
            calories = 430,
            rating = 0.0,
            matchPercent = 88,
            imageKey = "mam_com_ca_kho",
            authorName = "BếpAI",
            aiTip = "Lót một lớp gừng hoặc đầu hành dưới đáy nồi đất giúp cá không bị dính cháy khi kho cạn.",
            source = "catalog",
            favorite = false,
            ingredients = listOf(
                RecipeIngredient("Cá basa hoặc cá lóc khứa", "500", "g", false),
                RecipeIngredient("Thịt ba chỉ cắt nhỏ", "100", "g", true),
                RecipeIngredient("Nước mắm ngon", "3", "muỗng canh", true),
                RecipeIngredient("Tiêu hạt & ớt tươi", "1", "nhánh", true),
                RecipeIngredient("Hành tím & tỏi", "2", "củ", true)
            ),
            steps = listOf(
                RecipeStep(1, "Ướp cá thấm vị", "Rửa cá bằng nước muối loãng cho hết nhớt, ướp với nước mắm, đường, hành tỏi băm và tiêu 20 phút.", 300, "Không bật lửa", "Ướp kỹ giúp thịt cá săn chắc không bị bở."),
                RecipeStep(2, "Áp chảo ba chỉ & xếp cá", "Thắng tóp mỡ ba chỉ dưới đáy nồi đất rồi xếp cá nhẹ nhàng lên trên.", 180, "Lửa vừa", "Dùng nồi đất giữ nhiệt lâu và dậy mùi thơm."),
                RecipeStep(3, "Kho kẹo nước & rắc tiêu", "Đun sôi nhẹ rồi hạ lửa nhỏ kho 25 phút đến khi nước sốt sánh kẹo, rắc tiêu và ớt.", 900, "Lửa nhỏ", "Trở nhẹ mặt cá 1 lần giữa chừng.")
            ),
            tags = listOf("Cơm nhà", "Cá kho", "Đậm đà")
        )
    )

}
