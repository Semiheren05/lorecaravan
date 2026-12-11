package com.semiheren.lorecaravan.build.internal.dto;

/**
 * Query parameters of the build and recipe lists. Everything is a string and unknown values are ignored, so a
 * malformed URL never fails. {@code cls} is the class slug (builds), {@code profession} the profession (recipes).
 */
public class ListRequest {

    private String cls;
    private String profession;
    private String playstyle;
    private String patch;
    private String current;
    private String sort;
    private String page;

    public ListRequest() {
    }

    public String getCls() { return cls; }
    public void setCls(String cls) { this.cls = cls; }
    public String getProfession() { return profession; }
    public void setProfession(String profession) { this.profession = profession; }
    public String getPlaystyle() { return playstyle; }
    public void setPlaystyle(String playstyle) { this.playstyle = playstyle; }
    public String getPatch() { return patch; }
    public void setPatch(String patch) { this.patch = patch; }
    public String getCurrent() { return current; }
    public void setCurrent(String current) { this.current = current; }
    public String getSort() { return sort; }
    public void setSort(String sort) { this.sort = sort; }
    public String getPage() { return page; }
    public void setPage(String page) { this.page = page; }
}
