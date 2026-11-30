package com.stx.school.model;

/** 学生。学号是主键，不可修改。 */
public class Student {

    private String stuId;
    private String stuName;
    private String gender;
    private String major;
    private String mobile;
    private String mentor;
    private String province;
    private int score;
    /** 所属学院 id，允许为空，表示尚未分配学院。 */
    private Integer colId;
    /** 关联查出来的学院名，不是表字段。 */
    private String colName;

    public Student() {
    }

    public Student(String stuId, String stuName, String gender, String major,
                   String mobile, String mentor, String province, int score, Integer colId) {
        this.stuId = stuId;
        this.stuName = stuName;
        this.gender = gender;
        this.major = major;
        this.mobile = mobile;
        this.mentor = mentor;
        this.province = province;
        this.score = score;
        this.colId = colId;
    }

    public String getStuId() {
        return stuId;
    }

    public void setStuId(String stuId) {
        this.stuId = stuId;
    }

    public String getStuName() {
        return stuName;
    }

    public void setStuName(String stuName) {
        this.stuName = stuName;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getMajor() {
        return major;
    }

    public void setMajor(String major) {
        this.major = major;
    }

    public String getMobile() {
        return mobile;
    }

    public void setMobile(String mobile) {
        this.mobile = mobile;
    }

    public String getMentor() {
        return mentor;
    }

    public void setMentor(String mentor) {
        this.mentor = mentor;
    }

    public String getProvince() {
        return province;
    }

    public void setProvince(String province) {
        this.province = province;
    }

    public int getScore() {
        return score;
    }

    public void setScore(int score) {
        this.score = score;
    }

    public Integer getColId() {
        return colId;
    }

    public void setColId(Integer colId) {
        this.colId = colId;
    }

    public String getColName() {
        return colName;
    }

    public void setColName(String colName) {
        this.colName = colName;
    }

    @Override
    public String toString() {
        return stuId + "\t" + stuName + "\t" + gender + "\t" + major + "\t"
                + mobile + "\t" + mentor + "\t" + province + "\t" + score + "\t"
                + (colId == null ? "未分配" : colId);
    }
}
