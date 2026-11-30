package com.stx.school.model;

/** 学院。原来 CollegeManager 里那个 College 保留字段不变，方便和旧数据对齐。 */
public class College {

    private int colId;
    private String colName;
    private String colMaster;
    /** 该学院下的学生数，列表查询时带出来，省得前端再算一遍。 */
    private int studentCount;

    public College() {
    }

    public College(int colId, String colName, String colMaster) {
        this.colId = colId;
        this.colName = colName;
        this.colMaster = colMaster;
    }

    public int getColId() {
        return colId;
    }

    public void setColId(int colId) {
        this.colId = colId;
    }

    public String getColName() {
        return colName;
    }

    public void setColName(String colName) {
        this.colName = colName;
    }

    public String getColMaster() {
        return colMaster;
    }

    public void setColMaster(String colMaster) {
        this.colMaster = colMaster;
    }

    public int getStudentCount() {
        return studentCount;
    }

    public void setStudentCount(int studentCount) {
        this.studentCount = studentCount;
    }

    @Override
    public String toString() {
        return colId + "\t" + colName + "\t" + (colMaster == null ? "" : colMaster);
    }
}
