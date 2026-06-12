package com.atguigu.hllai.tools;

import com.atguigu.hllai.entity.Course;
import com.atguigu.hllai.entity.CourseReservation;
import com.atguigu.hllai.entity.School;
import com.atguigu.hllai.entity.query.CourseQuery;
import com.atguigu.hllai.entity.query.SchoolQuery;
import com.atguigu.hllai.entity.query.addCourseReservation;
import com.atguigu.hllai.service.ICourseReservationService;
import com.atguigu.hllai.service.ICourseService;
import com.atguigu.hllai.service.ISchoolService;
import com.baomidou.mybatisplus.extension.conditions.query.QueryChainWrapper;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class CourseTools {
    private final ICourseService courseService;
    private final ISchoolService schoolService;
    private final ICourseReservationService courseReservationService;

    public CourseTools(ICourseService courseService, ISchoolService schoolService, ICourseReservationService courseReservationService) {
        this.courseService = courseService;
        this.schoolService = schoolService;
        this.courseReservationService = courseReservationService;
    }

    @Tool(description = "根据条件查询课程")
    public List<Course> queryCourse(@ToolParam(description = "查询的条件") CourseQuery courseQuery){
        if (courseQuery==null){
            return courseService.list();
        }
        QueryChainWrapper<Course> wrapper = courseService.query()
                .eq(courseQuery.getType() != null, "course_type", courseQuery.getType())//Type='编程'
                .le(courseQuery.getEdu() != null, "edu", courseQuery.getEdu());//edu<=2
        if (courseQuery.getSorts()!=null&&!courseQuery.getSorts().isEmpty()){
            for (CourseQuery.Sort sort:courseQuery.getSorts()){
                wrapper.orderBy(true,sort.getAsc(),sort.getField());
            }
        }
        return wrapper.list();
    }

    @Tool(description = "根据用户查询合适校区")
    public List<School> querySchool(@ToolParam(description = "查询的条件") SchoolQuery schoolQuery){
        if(schoolQuery==null){
            return schoolService.list();
        }
        return schoolService.query()
                .eq(schoolQuery.getSchoolName()!=null,"school_name",schoolQuery.getSchoolName())
                .eq(schoolQuery.getCity()!=null,"city",schoolQuery.getCity())
                .list();
    }

    @Tool(description = "新增试听预约单")
    public Integer createCourseReservation(
            @ToolParam(description = "预约课程") String course,
            @ToolParam(description = "预约校区") String school,
            @ToolParam(description = "学生姓名") String studentName,
            @ToolParam(description = "联系电话") String contactInfo,
            @ToolParam(description = "备注", required = false) String remark) {

        if (course == null || course.isBlank()
                || school == null || school.isBlank()
                || studentName == null || studentName.isBlank()
                || contactInfo == null || contactInfo.isBlank()) {
            throw new IllegalArgumentException("预约课程、预约校区、学生姓名、联系电话不能为空");
        }

        CourseReservation reservation = new CourseReservation();
        reservation.setCourse(course);
        reservation.setSchool(school);
        reservation.setStudentName(studentName);
        reservation.setContactInfo(contactInfo);
        reservation.setRemark(remark);

        courseReservationService.save(reservation);

        return reservation.getId();
    }
}
