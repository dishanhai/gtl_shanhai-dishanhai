package com.dishanhai.gt_shanhai.client.gui.editorial;

import javax.xml.stream.*;
import java.io.*;
import java.util.Set;

/** Deliberately small vector profile. No scripts, external refs, CSS, image/use, filters, text or animation. */
final class EditorialSvg {
    private static final Set<String> TAGS=Set.of("svg","g","path","rect","circle","ellipse","line","polyline","polygon","title","desc");
    private static final Set<String> ATTRS=Set.of("viewBox","version","width","height","preserveAspectRatio","id","transform","d","x","y","x1","y1","x2","y2","rx","ry","cx","cy","r","points","fill","stroke","stroke-width","stroke-linecap","stroke-linejoin","stroke-dasharray","stroke-dashoffset","stroke-miterlimit","fill-rule","opacity","fill-opacity","stroke-opacity");
    static void validate(byte[] data)throws IOException{
        if(data.length>131072)throw new IOException("SVG size");
        var f=XMLInputFactory.newFactory();f.setProperty(XMLInputFactory.SUPPORT_DTD,false);
        f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES,false);
        f.setXMLResolver((a,b,c,d)->{throw new XMLStreamException("External XML disabled");});
        int depth=0,nodes=0;boolean root=false;
        try{
            var r=f.createXMLStreamReader(new ByteArrayInputStream(data));
            try{while(r.hasNext()){
                int ev=r.next();
                if(ev==XMLStreamConstants.START_ELEMENT){
                    var tag=r.getLocalName();var ns=r.getNamespaceURI();
                    if(++nodes>2048||++depth>24||!TAGS.contains(tag)||!("http://www.w3.org/2000/svg".equals(ns))||!root&&!tag.equals("svg"))throw new IOException("SVG element");
                    root=true;
                    if(r.getAttributeCount()>32)throw new IOException("SVG attributes");
                    for(int j=0;j<r.getAttributeCount();j++){
                        var v=r.getAttributeValue(j);
                        if(r.getAttributeNamespace(j)!=null || !ATTRS.contains(r.getAttributeLocalName(j))
                            || v.length()>8192 || !v.matches("[A-Za-z0-9#., +()%_\\-\\s]*") || v.toLowerCase(java.util.Locale.ROOT).contains("url"))throw new IOException("SVG attribute");
                    }
                }else if(ev==XMLStreamConstants.END_ELEMENT)depth--;
                else if(ev==XMLStreamConstants.DTD||ev==XMLStreamConstants.ENTITY_REFERENCE||ev==XMLStreamConstants.PROCESSING_INSTRUCTION)throw new IOException("SVG declaration");
            }}finally{r.close();}
            if(!root||depth!=0)throw new IOException("Missing SVG root");
        }catch(XMLStreamException e){throw new IOException("Malformed editorial SVG",e);}
    }
}
